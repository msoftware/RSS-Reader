package de.example.reader.ai;

import de.example.reader.ai.OpenAiCompatibleClient.ChatOptions;
import de.example.reader.ai.OpenAiCompatibleClient.ChatResult;
import de.example.reader.ai.OpenAiCompatibleClient.Message;
import de.example.reader.domain.AiResult;
import de.example.reader.domain.AiResultKind;
import de.example.reader.domain.Article;
import de.example.reader.repository.ArticleRepository;
import de.example.reader.service.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Zusammenfassung auf Knopfdruck (FA-K.3): drei bis fünf Kernpunkte, höchstens 120 Wörter, gestreamt und
 * gespeichert. Dieselbe Eingabe mit demselben Modell kostet nur einmal.
 */
@Service
public class SummaryService {

    /** Ergebnis; {@code cached} = ohne neuen Aufruf aus dem Speicher. */
    public record Summary(String text, String model, Instant createdAt, boolean cached) {
    }

    /** Eingabe für den Chat-Aufruf. */
    private record Input(Long articleId, String language, String title, String source, String text) {
    }

    static final int MAX_TEXT_CHARS = 12_000;
    static final int MAX_TOKENS = 400;

    private final AiGateway gateway;
    private final AiResultStore store;
    private final Prompts prompts;
    private final ArticleRepository articles;
    private final TransactionTemplate tx;

    public SummaryService(AiGateway gateway, AiResultStore store, Prompts prompts, ArticleRepository articles,
                          TransactionTemplate tx) {
        this.gateway = gateway;
        this.store = store;
        this.prompts = prompts;
        this.articles = articles;
        this.tx = tx;
    }

    /** Gespeicherte Zusammenfassung zum aktuellen Modell und Text, ohne Aufruf beim Anbieter. */
    public Optional<Summary> cached(Long articleId) {
        AiSettings s = gateway.settings();
        if (!s.enabled() || !s.features().summary() || s.chatModel() == null) {
            return Optional.empty();
        }
        Input input = input(articleId, s.language());
        return store.find(AiResultKind.SUMMARY, s.chatModel(), hash(input))
                .map(r -> new Summary(r.getContent(), r.getModel(), r.getCreatedAt(), true));
    }

    /** Liefert die gespeicherte Zusammenfassung oder erzeugt sie; {@code onDelta} bekommt den Text in Stücken. */
    public Summary summarize(Long articleId, Consumer<String> onDelta) {
        AiSettings s = gateway.settings();
        requireFeature(s);
        Input input = input(articleId, s.language());
        String model = gateway.chatModel();
        String hash = hash(input);
        Optional<AiResult> hit = store.find(AiResultKind.SUMMARY, model, hash);
        if (hit.isPresent()) {
            return new Summary(hit.get().getContent(), model, hit.get().getCreatedAt(), true);
        }
        List<Message> messages = List.of(
                Message.system(prompts.render("system", Map.of("language", input.language()))),
                Message.user(prompts.render("summary", Map.of(
                        "title", Prompts.articleText(input.title()),
                        "source", Prompts.articleText(input.source()),
                        "text", Prompts.articleText(input.text())))));
        ChatResult result = gateway.chatStream(messages, new ChatOptions(MAX_TOKENS, 0.2, false), onDelta);
        String text = result.content().strip();
        if (text.isEmpty()) {
            throw new AiException(AiException.Reason.INVALID_RESPONSE, "Das Modell hat keine Zusammenfassung geliefert.");
        }
        AiResult saved = store.save(articleId, AiResultKind.SUMMARY, model, hash, text, result);
        return new Summary(text, model, saved.getCreatedAt(), false);
    }

    static void requireFeature(AiSettings s) {
        if (!s.features().summary()) {
            throw new AiException(AiException.Reason.UNAVAILABLE, "Die Zusammenfassung ist in den KI-Einstellungen ausgeschaltet.");
        }
    }

    private Input input(Long articleId, String language) {
        return tx.execute(status -> {
            Article a = articles.findById(articleId).orElseThrow(() -> ApiException.notFound("Artikel nicht gefunden."));
            String text = AiText.plain(a.getContent());
            if (text.isEmpty()) {
                text = AiText.plain(a.getSummary());
            }
            return new Input(a.getId(), language, a.getTitle() == null ? "" : a.getTitle(),
                    a.getFeedTitle() == null ? "" : a.getFeedTitle(), AiText.truncate(text, MAX_TEXT_CHARS));
        });
    }

    private String hash(Input input) {
        return AiResultStore.hash(prompts.template("system"), prompts.template("summary"), input.language(),
                input.title(), input.source(), input.text());
    }
}
