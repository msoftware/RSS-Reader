package de.example.reader.ai;

import de.example.reader.ai.OpenAiCompatibleClient.ChatOptions;
import de.example.reader.ai.OpenAiCompatibleClient.ChatResult;
import de.example.reader.ai.OpenAiCompatibleClient.Message;
import de.example.reader.domain.AiResult;
import de.example.reader.domain.AiResultKind;
import de.example.reader.domain.Article;
import de.example.reader.domain.ArticleEmbedding;
import de.example.reader.repository.ArticleEmbeddingRepository;
import de.example.reader.repository.ArticleRepository;
import de.example.reader.search.SearchService;
import de.example.reader.service.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Fragen an die eigenen Artikel (FA-K.10): Antworten nur aus Artikeln mit Stern und gespeicherten Artikeln. Die
 * acht passendsten kommen aus der kombinierten Suche (Volltext und Vektoren, Reciprocal Rank Fusion).
 */
@Service
public class AskService {

    /** Eine nummerierte Quelle der Antwort. */
    public record Source(int number, Long id, Long feedId, String feedTitle, String title, String link,
                         Instant publishedAt) {
    }

    /** Antwort; ohne passende Artikel ohne Modell ({@code model == null}). */
    public record Answer(String text, List<Source> sources, String model, Instant createdAt, boolean cached) {
    }

    static final int MAX_QUESTION_CHARS = 500;
    static final int MAX_SOURCES = 8;
    static final int CANDIDATES = 50;
    static final int SOURCE_CHARS = 2_500;
    static final int MAX_TOKENS = 800;
    static final String NOTHING_FOUND =
            "Dazu steht nichts in deinen Artikeln mit Stern und deinen gespeicherten Artikeln.";
    static final String NOTHING_KEPT =
            "Du hast noch keine Artikel mit Stern und keine gespeicherten Artikel. Nur aus ihnen kommen Antworten.";

    private final AiGateway gateway;
    private final AiResultStore store;
    private final Prompts prompts;
    private final ArticleRepository articles;
    private final ArticleEmbeddingRepository embeddings;
    private final SearchService search;
    private final SemanticSearch semantic;
    private final RelatedService related;
    private final TransactionTemplate tx;

    public AskService(AiGateway gateway, AiResultStore store, Prompts prompts, ArticleRepository articles,
                      ArticleEmbeddingRepository embeddings, SearchService search, SemanticSearch semantic,
                      RelatedService related, TransactionTemplate tx) {
        this.gateway = gateway;
        this.store = store;
        this.prompts = prompts;
        this.articles = articles;
        this.embeddings = embeddings;
        this.search = search;
        this.semantic = semantic;
        this.related = related;
        this.tx = tx;
    }

    /**
     * Beantwortet eine Frage. {@code onSources} bekommt die Quellen, bevor der Text kommt; {@code onDelta}
     * den Text in Stücken.
     */
    public Answer ask(String rawQuestion, Consumer<List<Source>> onSources, Consumer<String> onDelta) {
        AiSettings s = gateway.settings();
        if (!s.features().ask()) {
            throw new AiException(AiException.Reason.UNAVAILABLE, "Fragen sind in den KI-Einstellungen ausgeschaltet.");
        }
        String question = rawQuestion == null ? "" : rawQuestion.strip().replaceAll("\\s+", " ");
        if (question.isEmpty()) {
            throw ApiException.badRequest("Bitte eine Frage eingeben.");
        }
        if (question.length() > MAX_QUESTION_CHARS) {
            throw ApiException.badRequest("Eine Frage darf höchstens " + MAX_QUESTION_CHARS + " Zeichen lang sein.");
        }
        String model = gateway.chatModel();
        List<Long> kept = tx.execute(status -> articles.findKeptIds());
        if (kept.isEmpty()) {
            onSources.accept(List.of());
            return new Answer(NOTHING_KEPT, List.of(), null, null, false);
        }
        List<Article> found = retrieve(question, kept, s);
        List<Source> sources = new ArrayList<>();
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < found.size(); i++) {
            Article a = found.get(i);
            sources.add(new Source(i + 1, a.getId(), a.getFeedId(), a.getFeedTitle(), a.getTitle(), a.getLink(),
                    a.getPublishedAt()));
            String body = AiText.plain(a.getContent());
            if (body.isEmpty()) {
                body = AiText.plain(a.getSummary());
            }
            text.append("<article nr=\"").append(i + 1).append("\">\n")
                    .append("Titel: ").append(Prompts.articleText(a.getTitle() == null ? "" : a.getTitle())).append('\n')
                    .append("Quelle: ").append(Prompts.articleText(a.getFeedTitle() == null ? "" : a.getFeedTitle()))
                    .append('\n')
                    .append("Datum: ").append(a.getPublishedAt().toString(), 0, 10).append("\n\n")
                    .append(Prompts.articleText(AiText.truncate(body, SOURCE_CHARS))).append("\n</article>\n");
        }
        onSources.accept(sources);
        if (sources.isEmpty()) {
            return new Answer(NOTHING_FOUND, List.of(), null, null, false);
        }
        String articlesText = text.toString().strip();
        String hash = AiResultStore.hash(prompts.template("system"), prompts.template("ask"), s.language(), question,
                articlesText);
        Optional<AiResult> hit = store.find(AiResultKind.ANSWER, model, hash);
        if (hit.isPresent()) {
            return new Answer(hit.get().getContent(), sources, model, hit.get().getCreatedAt(), true);
        }
        List<Message> messages = List.of(
                Message.system(prompts.render("system", Map.of("language", s.language()))),
                Message.user(prompts.render("ask", Map.of("question", question, "articles", articlesText))));
        ChatResult result = gateway.chatStream(messages, new ChatOptions(MAX_TOKENS, 0.2, false), onDelta);
        String answer = result.content().strip();
        if (answer.isEmpty()) {
            throw new AiException(AiException.Reason.INVALID_RESPONSE, "Das Modell hat keine Antwort geliefert.");
        }
        AiResult saved = store.save(null, AiResultKind.ANSWER, model, hash, answer, result);
        return new Answer(answer, sources, model, saved.getCreatedAt(), false);
    }

    /** Die passendsten Artikel unter {@code kept}: Volltext und, falls möglich, Vektoren über RRF. */
    List<Article> retrieve(String question, List<Long> kept, AiSettings s) {
        List<Long> textIds = search.anyWordIds(question, kept, CANDIDATES);
        List<Long> vectorIds = List.of();
        if (related.vectorReason(s, true, "Fragen") == null) {
            try {
                vectorIds = nearestAmong(semantic.queryVector(question), kept, s);
            } catch (AiException e) {
                // Embeddings gerade nicht erreichbar: es bleibt der Volltext
            }
        }
        Map<Long, Double> scores = new LinkedHashMap<>();
        for (int i = 0; i < textIds.size(); i++) {
            scores.merge(textIds.get(i), 1.0 / (60 + i + 1), Double::sum);
        }
        for (int i = 0; i < vectorIds.size(); i++) {
            scores.merge(vectorIds.get(i), 1.0 / (60 + i + 1), Double::sum);
        }
        List<Long> best = scores.entrySet().stream()
                .sorted(Map.Entry.<Long, Double>comparingByValue().reversed())
                .limit(MAX_SOURCES).map(Map.Entry::getKey).toList();
        if (best.isEmpty()) {
            return List.of();
        }
        return tx.execute(status -> {
            Map<Long, Article> byId = articles.findAllWithFeed(best).stream()
                    .collect(Collectors.toMap(Article::getId, Function.identity()));
            List<Article> result = best.stream().map(byId::get).filter(a -> a != null).toList();
            // Lazy-Felder laden, bevor die Transaktion endet
            result.forEach(a -> {
                a.getContent();
                a.getFeedTitle();
            });
            return result;
        });
    }

    private List<Long> nearestAmong(float[] question, List<Long> kept, AiSettings s) {
        List<VectorIndex.Hit> hits = new ArrayList<>();
        for (int i = 0; i < kept.size(); i += 1000) {
            List<Long> chunk = kept.subList(i, Math.min(kept.size(), i + 1000));
            List<ArticleEmbedding> vectors = tx.execute(status ->
                    embeddings.findCurrent(chunk, s.embeddingModel(), s.embeddingDimensions()));
            for (ArticleEmbedding e : vectors) {
                hits.add(new VectorIndex.Hit(e.getArticleId(), AiText.dot(question, e.getVector())));
            }
        }
        hits.sort(Comparator.comparingDouble(VectorIndex.Hit::similarity).reversed());
        return SemanticSearch.relevant(hits.size() > CANDIDATES ? hits.subList(0, CANDIDATES) : hits);
    }
}
