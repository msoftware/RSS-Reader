package de.example.reader.ai;

import de.example.reader.ai.OpenAiCompatibleClient.ChatOptions;
import de.example.reader.ai.OpenAiCompatibleClient.ChatResult;
import de.example.reader.ai.OpenAiCompatibleClient.Message;
import de.example.reader.domain.AiResult;
import de.example.reader.domain.AiResultKind;
import de.example.reader.domain.Article;
import de.example.reader.repository.ArticleRepository;
import de.example.reader.service.ApiException;
import org.jsoup.Jsoup;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Übersetzung fremdsprachiger Artikel in die Ausgabesprache (FA-K.12), gestreamt und gespeichert wie die
 * Zusammenfassung. Übersetzt wird ein schlankes HTML ({@link TranslationHtml}), damit Tabellen, Listen,
 * Überschriften und Links erhalten bleiben.
 */
@Service
public class TranslationService {

    /**
     * Ergebnis; {@code text} beginnt mit dem übersetzten Titel in der ersten Zeile, nach einer Leerzeile folgt
     * der Artikel als bereinigtes HTML.
     *
     * @param truncated nur der Anfang des Artikels wurde übersetzt
     */
    public record Translation(String text, String model, Instant createdAt, boolean cached, boolean truncated) {
    }

    private record Input(String language, String title, String html, List<String> links, boolean truncated) {
    }

    private static final java.util.regex.Pattern TITLE_PREFIX =
            java.util.regex.Pattern.compile("^(?i:titel|title)\\s*:\\s*");

    /** Obergrenze für das HTML, das ans Modell geht. */
    static final int MAX_HTML_CHARS = 16_000;
    /** HTML-Tags kosten auch in der Antwort Tokens. */
    static final int MAX_TOKENS = 8_000;

    private final AiGateway gateway;
    private final AiResultStore store;
    private final Prompts prompts;
    private final ArticleRepository articles;
    private final TransactionTemplate tx;

    public TranslationService(AiGateway gateway, AiResultStore store, Prompts prompts, ArticleRepository articles,
                              TransactionTemplate tx) {
        this.gateway = gateway;
        this.store = store;
        this.prompts = prompts;
        this.articles = articles;
        this.tx = tx;
    }

    /** Gespeicherte Übersetzung zum aktuellen Modell und Text, ohne Aufruf beim Anbieter. */
    public Optional<Translation> cached(Long articleId) {
        AiSettings s = gateway.settings();
        if (!s.enabled() || !s.features().translation() || s.chatModel() == null) {
            return Optional.empty();
        }
        Input input = input(articleId, s.language());
        return store.find(AiResultKind.TRANSLATION, s.chatModel(), hash(input))
                .map(r -> new Translation(r.getContent(), r.getModel(), r.getCreatedAt(), true, input.truncated()));
    }

    /** Liefert die gespeicherte Übersetzung oder erzeugt sie; {@code onDelta} bekommt den Text in Stücken. */
    public Translation translate(Long articleId, Consumer<String> onDelta) {
        AiSettings s = gateway.settings();
        if (!s.features().translation()) {
            throw new AiException(AiException.Reason.UNAVAILABLE, "Die Übersetzung ist in den KI-Einstellungen ausgeschaltet.");
        }
        Input input = input(articleId, s.language());
        if (input.html().isEmpty() && input.title().isEmpty()) {
            throw ApiException.badRequest("Der Artikel hat keinen Text zum Übersetzen.");
        }
        String model = gateway.chatModel();
        String hash = hash(input);
        Optional<AiResult> hit = store.find(AiResultKind.TRANSLATION, model, hash);
        if (hit.isPresent()) {
            return new Translation(hit.get().getContent(), model, hit.get().getCreatedAt(), true, input.truncated());
        }
        List<Message> messages = List.of(
                Message.system(prompts.render("system", Map.of("language", input.language()))),
                Message.user(prompts.render("translation", Map.of(
                        "title", Prompts.articleText(input.title()),
                        "text", Prompts.articleText(input.html())))));
        ChatResult result = gateway.chatStream(messages, new ChatOptions(MAX_TOKENS, 0.1, false), onDelta);
        String text = clean(result.content(), input.links());
        if (text.isEmpty()) {
            throw new AiException(AiException.Reason.INVALID_RESPONSE, "Das Modell hat keine Übersetzung geliefert.");
        }
        AiResult saved = store.save(articleId, AiResultKind.TRANSLATION, model, hash, text, result);
        return new Translation(text, model, saved.getCreatedAt(), false, input.truncated());
    }

    /** Erste Zeile ist der Titel als Text, der Rest HTML; beides wird bereinigt. */
    static String clean(String answer, List<String> links) {
        String text = answer == null ? "" : answer.strip();
        int end = text.indexOf('\n');
        String title = end < 0 ? text : text.substring(0, end);
        String body = end < 0 ? "" : TranslationHtml.restore(text.substring(end + 1), links);
        title = Jsoup.parse(title).text().strip(); // falls das Modell den Titel doch als <h1> schreibt
        title = TITLE_PREFIX.matcher(title).replaceFirst(""); // „Titel:“ aus dem Prompt übernommen
        return body.isEmpty() ? title : title + "\n\n" + body;
    }

    private Input input(Long articleId, String language) {
        return tx.execute(status -> {
            Article a = articles.findById(articleId).orElseThrow(() -> ApiException.notFound("Artikel nicht gefunden."));
            TranslationHtml.Prepared prepared = TranslationHtml.prepare(a.getContent(), MAX_HTML_CHARS);
            if (prepared.html().isEmpty()) {
                prepared = TranslationHtml.prepare(a.getSummary(), MAX_HTML_CHARS);
            }
            return new Input(language, a.getTitle() == null ? "" : a.getTitle(), prepared.html(), prepared.links(),
                    prepared.truncated());
        });
    }

    private String hash(Input input) {
        return AiResultStore.hash(prompts.template("system"), prompts.template("translation"), input.language(),
                input.title(), input.html(), String.join("\n", input.links()));
    }
}
