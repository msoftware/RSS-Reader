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
import de.example.reader.service.ApiException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Digest für eine Ansicht (FA-K.8): bis zu 100 ungelesene Artikel, über Embeddings nach Themen gruppiert;
 * das Chat-Modell schreibt je Thema eine Überschrift und zwei Sätze und nennt die Artikel-IDs als JSON.
 */
@Service
public class DigestService {

    public record DigestArticle(Long id, Long feedId, String feedTitle, String title, String link) {
    }

    public record Topic(String title, String text, List<DigestArticle> articles) {
    }

    /** {@code articleIds}: alle im Digest genannten Artikel, für „Abgedeckte als gelesen markieren“. */
    public record Digest(List<Topic> topics, List<Long> articleIds, int inputCount, boolean cached, Instant createdAt) {
    }

    /** Vom Modell geliefertes Thema mit geprüften IDs. */
    record RawTopic(String title, String text, List<Long> articleIds) {
    }

    static final int MAX_ARTICLES = 100;
    static final int MAX_GROUPS = 15;
    static final double GROUP_SIMILARITY = 0.6;
    static final int SNIPPET_CHARS = 300;
    static final int MAX_TOKENS = 2500;

    private final AiGateway gateway;
    private final AiResultStore store;
    private final Prompts prompts;
    private final ArticleRepository articles;
    private final ArticleEmbeddingRepository embeddings;
    private final TransactionTemplate tx;
    private final JsonMapper json;
    private final Clock clock;

    public DigestService(AiGateway gateway, AiResultStore store, Prompts prompts, ArticleRepository articles,
                         ArticleEmbeddingRepository embeddings, TransactionTemplate tx, JsonMapper json, Clock clock) {
        this.gateway = gateway;
        this.store = store;
        this.prompts = prompts;
        this.articles = articles;
        this.embeddings = embeddings;
        this.tx = tx;
        this.json = json;
        this.clock = clock;
    }

    /** @param since {@code yesterday}, {@code 3d} oder {@code 7d} */
    public Digest create(Long feedId, Long feedFolderId, String since) {
        AiSettings s = gateway.settings();
        if (!s.features().digest()) {
            throw new AiException(AiException.Reason.UNAVAILABLE, "Der Digest ist in den KI-Einstellungen ausgeschaltet.");
        }
        Instant from = since(since);
        List<Article> candidates = tx.execute(status -> {
            List<Article> list = articles.findDigestCandidates(from, feedId, feedFolderId, PageRequest.of(0, MAX_ARTICLES));
            list.forEach(a -> a.getFeedTitle());
            return list;
        });
        if (candidates == null || candidates.isEmpty()) {
            return new Digest(List.of(), List.of(), 0, false, clock.instant());
        }
        String model = gateway.chatModel();
        List<List<Article>> groups = group(candidates, s);
        String groupText = format(groups);
        String hash = AiResultStore.hash(prompts.template("system"), prompts.template("digest"), s.language(), groupText);
        Map<Long, Article> byId = candidates.stream().collect(Collectors.toMap(Article::getId, Function.identity()));
        var hit = store.find(AiResultKind.DIGEST, model, hash);
        if (hit.isPresent()) {
            List<RawTopic> topics = parse(hit.get().getContent(), byId.keySet());
            if (topics != null) {
                return result(topics, byId, candidates.size(), true, hit.get().getCreatedAt());
            }
        }
        List<Message> messages = List.of(
                Message.system(prompts.render("system", Map.of("language", s.language()))),
                Message.user(prompts.render("digest", Map.of("groups", groupText))));
        List<RawTopic> topics = null;
        ChatResult result = null;
        for (int attempt = 0; attempt < 2 && topics == null; attempt++) {
            result = gateway.chat(messages, new ChatOptions(MAX_TOKENS, 0.2, true), false);
            topics = parse(result.content(), byId.keySet());
        }
        if (topics == null) {
            throw new AiException(AiException.Reason.INVALID_RESPONSE,
                    "Der Digest konnte nicht erstellt werden: Das Modell hat zweimal kein gültiges JSON geliefert.");
        }
        AiResult saved = store.save(null, AiResultKind.DIGEST, model, hash, write(topics), result);
        return result(topics, byId, candidates.size(), false, saved.getCreatedAt());
    }

    Instant since(String since) {
        ZoneId zone = ZoneId.systemDefault();
        return switch (since == null ? "yesterday" : since) {
            case "yesterday" -> LocalDate.ofInstant(clock.instant(), zone).minusDays(1).atStartOfDay(zone).toInstant();
            case "3d" -> clock.instant().minus(Duration.ofDays(3));
            case "7d" -> clock.instant().minus(Duration.ofDays(7));
            default -> throw ApiException.badRequest("since muss yesterday, 3d oder 7d sein.");
        };
    }

    /** Gruppiert Artikel über die Nähe zum Mittelwert der Gruppe; Artikel ohne Vektor bleiben einzeln. */
    List<List<Article>> group(List<Article> candidates, AiSettings s) {
        Map<Long, float[]> vectors = new HashMap<>();
        if (s.embeddingModel() != null) {
            embeddings.findCurrent(candidates.stream().map(Article::getId).toList(), s.embeddingModel(), s.embeddingDimensions())
                    .forEach(e -> vectors.put(e.getArticleId(), e.getVector()));
        }
        List<List<Article>> groups = new ArrayList<>();
        List<float[]> sums = new ArrayList<>();
        for (Article a : candidates) {
            float[] v = vectors.get(a.getId());
            int best = -1;
            double bestScore = GROUP_SIMILARITY;
            if (v != null) {
                for (int i = 0; i < groups.size(); i++) {
                    if (sums.get(i) == null) {
                        continue;
                    }
                    double score = AiText.dot(v, AiText.normalize(sums.get(i)));
                    if (score >= bestScore) {
                        best = i;
                        bestScore = score;
                    }
                }
            }
            if (best < 0) {
                groups.add(new ArrayList<>(List.of(a)));
                sums.add(v == null ? null : v.clone());
            } else {
                groups.get(best).add(a);
                float[] sum = sums.get(best);
                for (int i = 0; i < sum.length; i++) {
                    sum[i] += v[i];
                }
            }
        }
        groups.sort(Comparator.comparingInt((List<Article> g) -> g.size()).reversed());
        if (groups.size() > MAX_GROUPS) {
            List<Article> rest = groups.subList(MAX_GROUPS - 1, groups.size()).stream().flatMap(List::stream).toList();
            groups = new ArrayList<>(groups.subList(0, MAX_GROUPS - 1));
            groups.add(new ArrayList<>(rest));
        }
        return groups;
    }

    private static String format(List<List<Article>> groups) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < groups.size(); i++) {
            text.append("<group nr=\"").append(i + 1).append("\">\n");
            for (Article a : groups.get(i)) {
                String snippet = AiText.plain(a.getSummary());
                if (snippet.isEmpty()) {
                    snippet = AiText.plain(a.getContent());
                }
                text.append("<article id=\"").append(a.getId()).append("\">\n")
                        .append("Titel: ").append(Prompts.articleText(a.getTitle() == null ? "" : a.getTitle())).append('\n')
                        .append("Quelle: ").append(Prompts.articleText(a.getFeedTitle())).append('\n')
                        .append(Prompts.articleText(AiText.truncate(snippet, SNIPPET_CHARS))).append('\n')
                        .append("</article>\n");
            }
            text.append("</group>\n");
        }
        return text.toString().strip();
    }

    /** Prüft das Schema; {@code null} bei ungültigem JSON. Unbekannte IDs werden verworfen. */
    List<RawTopic> parse(String content, Set<Long> knownIds) {
        JsonNode root;
        try {
            root = json.readTree(stripFence(content));
        } catch (JacksonException e) {
            return null;
        }
        JsonNode topics = root.path("topics");
        if (!topics.isArray()) {
            return null;
        }
        List<RawTopic> result = new ArrayList<>();
        Set<Long> used = new LinkedHashSet<>();
        for (JsonNode t : topics) {
            if (!t.path("title").isString() || !t.path("text").isString() || !t.path("articleIds").isArray()) {
                return null;
            }
            List<Long> ids = new ArrayList<>();
            for (JsonNode id : t.path("articleIds")) {
                long value = id.isNumber() ? id.asLong() : id.isString() ? parseLong(id.asString()) : -1;
                if (knownIds.contains(value) && used.add(value)) {
                    ids.add(value);
                }
            }
            String title = t.path("title").asString().strip();
            if (!ids.isEmpty() && !title.isEmpty()) {
                result.add(new RawTopic(AiText.truncate(title, 200), AiText.truncate(t.path("text").asString().strip(), 1000), ids));
            }
        }
        return result.isEmpty() ? null : result;
    }

    private static String stripFence(String content) {
        String text = content.strip();
        if (text.startsWith("```")) {
            text = text.replaceFirst("^```(?:json)?\\s*", "").replaceFirst("\\s*```$", "");
        }
        return text;
    }

    private static long parseLong(String value) {
        try {
            return Long.parseLong(value.strip());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private String write(List<RawTopic> topics) {
        return json.writeValueAsString(Map.of("topics", topics));
    }

    private static Digest result(List<RawTopic> topics, Map<Long, Article> byId, int inputCount, boolean cached,
                                 Instant createdAt) {
        List<Topic> out = new ArrayList<>();
        List<Long> covered = new ArrayList<>();
        for (RawTopic t : topics) {
            List<DigestArticle> list = t.articleIds().stream().map(byId::get)
                    .map(a -> new DigestArticle(a.getId(), a.getFeedId(), a.getFeedTitle(), a.getTitle(), a.getLink()))
                    .toList();
            covered.addAll(t.articleIds());
            out.add(new Topic(t.title(), t.text(), list));
        }
        return new Digest(out, covered, inputCount, cached, createdAt);
    }
}
