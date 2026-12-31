package de.example.reader.ai;

import de.example.reader.ai.OpenAiCompatibleClient.ChatOptions;
import de.example.reader.ai.OpenAiCompatibleClient.ChatResult;
import de.example.reader.ai.OpenAiCompatibleClient.Message;
import de.example.reader.domain.AiResult;
import de.example.reader.domain.AiResultKind;
import de.example.reader.domain.Article;
import de.example.reader.fetch.TextUtils;
import de.example.reader.repository.ArticleRepository;
import de.example.reader.service.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Einschätzung auf Knopfdruck, wie wahrscheinlich ein Artikel von einer KI geschrieben wurde. Das Chat-Modell
 * nennt eine Wahrscheinlichkeit und die Merkmale dafür und dagegen. Verlässlich ist das nicht; die Oberfläche
 * sagt das dazu. Gespeichert wie die Zusammenfassung: derselbe Text mit demselben Modell kostet nur einmal.
 */
@Service
public class AuthorshipService {

    /**
     * @param probability  0 (sicher Mensch) bis 100 (sicher KI)
     * @param level        {@code low}, {@code unclear} oder {@code high}
     * @param words        Wörter, auf denen die Einschätzung beruht
     * @param excerptOnly  nur der Anrisstext aus dem Feed lag vor
     */
    public record Assessment(int probability, String level, String summary, List<String> aiSignals,
                             List<String> humanSignals, int words, boolean excerptOnly, String model,
                             Instant createdAt, boolean cached) {
    }

    private record Input(String language, String title, String source, String text, int words, boolean excerptOnly) {
    }

    record Parsed(int probability, String summary, List<String> aiSignals, List<String> humanSignals) {
    }

    static final int MAX_TEXT_CHARS = 12_000;
    /** Unterhalb davon ist jede Einschätzung geraten. */
    static final int MIN_WORDS = 80;
    static final int MAX_TOKENS = 600;
    static final int MAX_SIGNALS = 3;

    private final AiGateway gateway;
    private final AiResultStore store;
    private final Prompts prompts;
    private final ArticleRepository articles;
    private final TransactionTemplate tx;
    private final JsonMapper json;

    public AuthorshipService(AiGateway gateway, AiResultStore store, Prompts prompts, ArticleRepository articles,
                             TransactionTemplate tx, JsonMapper json) {
        this.gateway = gateway;
        this.store = store;
        this.prompts = prompts;
        this.articles = articles;
        this.tx = tx;
        this.json = json;
    }

    /** Gespeicherte Einschätzung zum aktuellen Modell und Text, ohne Aufruf beim Anbieter. */
    public Optional<Assessment> cached(Long articleId) {
        AiSettings s = gateway.settings();
        if (!s.enabled() || !s.features().authorship() || s.chatModel() == null) {
            return Optional.empty();
        }
        Input input = input(articleId, s.language());
        return store.find(AiResultKind.AUTHORSHIP, s.chatModel(), hash(input))
                .flatMap(r -> parse(r.getContent())
                        .map(p -> assessment(p, input, r.getModel(), r.getCreatedAt(), true)));
    }

    /** Liefert die gespeicherte Einschätzung oder erstellt sie. */
    public Assessment assess(Long articleId) {
        AiSettings s = gateway.settings();
        if (!s.features().authorship()) {
            throw new AiException(AiException.Reason.UNAVAILABLE,
                    "Die KI-Einschätzung ist in den KI-Einstellungen ausgeschaltet.");
        }
        Input input = input(articleId, s.language());
        if (input.words() < MIN_WORDS) {
            throw ApiException.badRequest("Der Artikel hat zu wenig Text für eine Einschätzung (" + input.words()
                    + " Wörter, nötig sind mindestens " + MIN_WORDS + ").");
        }
        String model = gateway.chatModel();
        String hash = hash(input);
        Optional<AiResult> hit = store.find(AiResultKind.AUTHORSHIP, model, hash);
        if (hit.isPresent()) {
            Optional<Parsed> parsed = parse(hit.get().getContent());
            if (parsed.isPresent()) {
                return assessment(parsed.get(), input, model, hit.get().getCreatedAt(), true);
            }
        }
        List<Message> messages = List.of(
                Message.system(prompts.render("system", Map.of("language", input.language()))),
                Message.user(prompts.render("authorship", Map.of(
                        "title", Prompts.articleText(input.title()),
                        "source", Prompts.articleText(input.source()),
                        "text", Prompts.articleText(input.text())))));
        Optional<Parsed> parsed = Optional.empty();
        ChatResult result = null;
        for (int attempt = 0; attempt < 2 && parsed.isEmpty(); attempt++) {
            result = gateway.chat(messages, new ChatOptions(MAX_TOKENS, 0.1, true), false);
            parsed = parse(result.content());
        }
        if (parsed.isEmpty()) {
            throw new AiException(AiException.Reason.INVALID_RESPONSE,
                    "Das Modell hat zweimal keine gültige Einschätzung geliefert.");
        }
        AiResult saved = store.save(articleId, AiResultKind.AUTHORSHIP, model, hash, write(parsed.get()), result);
        return assessment(parsed.get(), input, model, saved.getCreatedAt(), false);
    }

    static String level(int probability) {
        return probability < 35 ? "low" : probability <= 65 ? "unclear" : "high";
    }

    private static Assessment assessment(Parsed p, Input input, String model, Instant createdAt, boolean cached) {
        return new Assessment(p.probability(), level(p.probability()), p.summary(), p.aiSignals(), p.humanSignals(),
                input.words(), input.excerptOnly(), model, createdAt, cached);
    }

    /** Liest die Antwort des Modells; Zahlen auch als Text, Listen gekürzt. Leer bei ungültiger Antwort. */
    Optional<Parsed> parse(String content) {
        if (content == null) {
            return Optional.empty();
        }
        String text = content.strip();
        if (text.startsWith("```")) {
            text = text.replaceFirst("^```(?:json)?\\s*", "").replaceFirst("\\s*```$", "");
        }
        JsonNode root;
        try {
            root = json.readTree(text);
        } catch (JacksonException e) {
            return Optional.empty();
        }
        JsonNode value = root.path("probability");
        Integer probability = null;
        if (value.isNumber()) {
            probability = (int) Math.round(value.asDouble());
        } else if (value.isString()) {
            try {
                probability = (int) Math.round(Double.parseDouble(value.asString().replace("%", "").strip()));
            } catch (NumberFormatException e) {
                return Optional.empty();
            }
        }
        if (probability == null) {
            return Optional.empty();
        }
        String summary = root.path("summary").isString() ? clip(root.path("summary").asString(), 300) : "";
        return Optional.of(new Parsed(Math.clamp(probability, 0, 100), summary,
                signals(root.path("aiSignals")), signals(root.path("humanSignals"))));
    }

    private static List<String> signals(JsonNode node) {
        List<String> out = new ArrayList<>();
        node.forEach(item -> {
            if (item.isString() && !item.asString().isBlank() && out.size() < MAX_SIGNALS) {
                out.add(clip(item.asString(), 150));
            }
        });
        return List.copyOf(out);
    }

    private static String clip(String text, int max) {
        String clean = text.strip().replaceAll("\\s+", " ");
        return clean.length() <= max ? clean : TextUtils.limit(clean, max - 1).strip() + "…";
    }

    private String write(Parsed p) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("probability", p.probability());
        out.put("summary", p.summary());
        out.put("aiSignals", p.aiSignals());
        out.put("humanSignals", p.humanSignals());
        return json.writeValueAsString(out);
    }

    private Input input(Long articleId, String language) {
        return tx.execute(status -> {
            Article a = articles.findById(articleId).orElseThrow(() -> ApiException.notFound("Artikel nicht gefunden."));
            String text = AiText.plain(a.getContent());
            boolean excerptOnly = text.isEmpty();
            if (excerptOnly) {
                text = AiText.plain(a.getSummary());
            }
            text = AiText.truncate(text, MAX_TEXT_CHARS);
            int words = text.isBlank() ? 0 : text.strip().split("\\s+").length;
            return new Input(language, a.getTitle() == null ? "" : a.getTitle(),
                    a.getFeedTitle() == null ? "" : a.getFeedTitle(), text, words, excerptOnly);
        });
    }

    private String hash(Input input) {
        return AiResultStore.hash(prompts.template("system"), prompts.template("authorship"), input.language(),
                input.title(), input.source(), input.text());
    }
}
