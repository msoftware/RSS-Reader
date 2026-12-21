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
 * Übersetzung fremdsprachiger Artikel in die Ausgabesprache (FA-K.12), gestreamt und gespeichert wie die
 * Zusammenfassung. Übersetzt wird der Klartext mit Absätzen, nicht das HTML.
 */
@Service
public class TranslationService {

    /**
     * Ergebnis; {@code text} beginnt mit dem übersetzten Titel in der ersten Zeile.
     *
     * @param truncated nur der Anfang des Artikels wurde übersetzt
     */
    public record Translation(String text, String model, Instant createdAt, boolean cached, boolean truncated) {
    }

    private record Input(String language, String title, String text, boolean truncated) {
    }

    static final int MAX_TEXT_CHARS = 12_000;
    static final int MAX_TOKENS = 4_000;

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
        if (input.text().isEmpty() && input.title().isEmpty()) {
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
                        "text", Prompts.articleText(input.text())))));
        ChatResult result = gateway.chatStream(messages, new ChatOptions(MAX_TOKENS, 0.1, false), onDelta);
        String text = result.content().strip();
        if (text.isEmpty()) {
            throw new AiException(AiException.Reason.INVALID_RESPONSE, "Das Modell hat keine Übersetzung geliefert.");
        }
        AiResult saved = store.save(articleId, AiResultKind.TRANSLATION, model, hash, text, result);
        return new Translation(text, model, saved.getCreatedAt(), false, input.truncated());
    }

    private Input input(Long articleId, String language) {
        return tx.execute(status -> {
            Article a = articles.findById(articleId).orElseThrow(() -> ApiException.notFound("Artikel nicht gefunden."));
            String text = AiText.paragraphs(a.getContent());
            if (text.isEmpty()) {
                text = AiText.paragraphs(a.getSummary());
            }
            boolean truncated = text.length() > MAX_TEXT_CHARS;
            return new Input(language, a.getTitle() == null ? "" : a.getTitle(), AiText.truncate(text, MAX_TEXT_CHARS),
                    truncated);
        });
    }

    private String hash(Input input) {
        return AiResultStore.hash(prompts.template("system"), prompts.template("translation"), input.language(),
                input.title(), input.text());
    }
}
