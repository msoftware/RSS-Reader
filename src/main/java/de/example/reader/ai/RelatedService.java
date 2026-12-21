package de.example.reader.ai;

import de.example.reader.domain.Article;
import de.example.reader.domain.ArticleEmbedding;
import de.example.reader.repository.ArticleEmbeddingRepository;
import de.example.reader.repository.ArticleRepository;
import de.example.reader.repository.SaveFolderRepository;
import de.example.reader.repository.SavedArticleRepository;
import de.example.reader.service.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Ähnliche Artikel (FA-K.6) und Vorschläge für Speicherordner (FA-K.7), beides nur über Vektoren. */
@Service
public class RelatedService {

    public record SimilarArticle(Long id, Long feedId, String feedTitle, String title, String link,
                                 Instant publishedAt, boolean read, double similarity) {
    }

    public record FolderSuggestion(Long folderId, String name, double similarity) {
    }

    static final int SIMILAR_COUNT = 3;
    static final double SIMILAR_MIN = 0.5;
    static final int SUGGESTION_COUNT = 2;
    static final int MIN_FOLDER_ARTICLES = 3;
    static final int MAX_FOLDER_ARTICLES = 200;
    static final double SUGGESTION_MIN = 0.3;

    private final AiGateway gateway;
    private final VectorIndex index;
    private final ArticleRepository articles;
    private final ArticleEmbeddingRepository embeddings;
    private final SavedArticleRepository savedArticles;
    private final SaveFolderRepository saveFolders;

    public RelatedService(AiGateway gateway, VectorIndex index, ArticleRepository articles,
                          ArticleEmbeddingRepository embeddings, SavedArticleRepository savedArticles,
                          SaveFolderRepository saveFolders) {
        this.gateway = gateway;
        this.index = index;
        this.articles = articles;
        this.embeddings = embeddings;
        this.savedArticles = savedArticles;
        this.saveFolders = saveFolders;
    }

    /** Bis zu drei ähnliche Artikel aus allen Abos, ohne Artikel desselben Clusters. */
    @Transactional(readOnly = true)
    public List<SimilarArticle> similar(Long articleId) {
        AiSettings s = require(gateway.settings(), gateway.settings().features().similar(), "Ähnliche Artikel");
        Article article = articles.findById(articleId).orElseThrow(() -> ApiException.notFound("Artikel nicht gefunden."));
        ArticleEmbedding own = current(s, articleId);
        if (own == null) {
            return List.of();
        }
        List<Long> nearest = index.nearest(own.getVector(), SIMILAR_COUNT * 4,
                new VectorIndex.Filter(null, null, articleId, null, null));
        Map<Long, ArticleEmbedding> vectors = byId(embeddings.findCurrent(nearest, s.embeddingModel(), s.embeddingDimensions()));
        Map<Long, Article> found = articles.findAllWithFeed(nearest).stream()
                .collect(Collectors.toMap(Article::getId, Function.identity()));
        List<SimilarArticle> result = new ArrayList<>();
        for (Long id : nearest) {
            Article a = found.get(id);
            ArticleEmbedding e = vectors.get(id);
            if (a == null || e == null || a.isHidden()
                    || article.getClusterId() != null && article.getClusterId().equals(a.getClusterId())) {
                continue;
            }
            double similarity = AiText.dot(own.getVector(), e.getVector());
            if (similarity < SIMILAR_MIN) {
                continue;
            }
            result.add(new SimilarArticle(a.getId(), a.getFeedId(), a.getFeedTitle(), a.getTitle(), a.getLink(),
                    a.getPublishedAt(), a.isRead(), similarity));
            if (result.size() == SIMILAR_COUNT) {
                break;
            }
        }
        return result;
    }

    /**
     * Bis zu zwei Speicherordner, deren Artikel im Mittel dem Artikel am ähnlichsten sind. Ordner mit weniger
     * als drei Artikeln und Ordner, in denen der Artikel schon liegt, bekommen keinen Vorschlag.
     */
    @Transactional(readOnly = true)
    public List<FolderSuggestion> folderSuggestions(Long articleId) {
        AiSettings s = require(gateway.settings(), gateway.settings().features().folderSuggestions(), "Ordnervorschläge");
        if (!articles.existsById(articleId)) {
            throw ApiException.notFound("Artikel nicht gefunden.");
        }
        ArticleEmbedding own = current(s, articleId);
        if (own == null) {
            return List.of();
        }
        Map<Long, List<Long>> folderArticles = new LinkedHashMap<>();
        Set<Long> containing = new HashSet<>();
        for (Object[] row : savedArticles.findAllFolderArticlePairs()) {
            Long folderId = (Long) row[0];
            Long id = (Long) row[1];
            if (id.equals(articleId)) {
                containing.add(folderId);
                continue;
            }
            List<Long> ids = folderArticles.computeIfAbsent(folderId, k -> new ArrayList<>());
            if (ids.size() < MAX_FOLDER_ARTICLES) {
                ids.add(id);
            }
        }
        folderArticles.keySet().removeAll(containing);
        folderArticles.values().removeIf(ids -> ids.size() < MIN_FOLDER_ARTICLES);
        if (folderArticles.isEmpty()) {
            return List.of();
        }
        Map<Long, ArticleEmbedding> vectors = byId(embeddings.findCurrent(
                folderArticles.values().stream().flatMap(List::stream).distinct().toList(),
                s.embeddingModel(), s.embeddingDimensions()));
        Map<Long, String> names = new HashMap<>();
        saveFolders.findAllById(folderArticles.keySet()).forEach(f -> names.put(f.getId(), f.getName()));
        List<FolderSuggestion> suggestions = new ArrayList<>();
        folderArticles.forEach((folderId, ids) -> {
            List<float[]> members = ids.stream().map(vectors::get).filter(Objects::nonNull)
                    .map(ArticleEmbedding::getVector).toList();
            if (members.size() < MIN_FOLDER_ARTICLES || !names.containsKey(folderId)) {
                return;
            }
            double similarity = AiText.dot(own.getVector(), AiText.normalize(mean(members)));
            if (similarity >= SUGGESTION_MIN) {
                suggestions.add(new FolderSuggestion(folderId, names.get(folderId), similarity));
            }
        });
        suggestions.sort(Comparator.comparingDouble(FolderSuggestion::similarity).reversed());
        return suggestions.stream().limit(SUGGESTION_COUNT).toList();
    }

    static float[] mean(List<float[]> vectors) {
        float[] sum = new float[vectors.getFirst().length];
        for (float[] v : vectors) {
            for (int i = 0; i < sum.length; i++) {
                sum[i] += v[i];
            }
        }
        for (int i = 0; i < sum.length; i++) {
            sum[i] /= vectors.size();
        }
        return sum;
    }

    private ArticleEmbedding current(AiSettings s, Long articleId) {
        return embeddings.findCurrent(List.of(articleId), s.embeddingModel(), s.embeddingDimensions())
                .stream().findFirst().orElse(null);
    }

    /** Prüft Schalter und Erreichbarkeit der Vektorfunktionen. */
    AiSettings require(AiSettings s, boolean feature, String label) {
        String reason = vectorReason(s, feature, label);
        if (reason != null) {
            throw new AiException(AiException.Reason.UNAVAILABLE, reason);
        }
        return s;
    }

    /** Grund, warum eine Vektorfunktion nicht geht, sonst {@code null}. */
    public String vectorReason(AiSettings s, boolean feature, String label) {
        String reason = gateway.availability(s).embeddingReason();
        if (reason != null) {
            return reason;
        }
        if (!feature) {
            return label + ": in den KI-Einstellungen ausgeschaltet.";
        }
        if (s.embeddingDimensions() != index.dimension()) {
            return "Neustart erforderlich: Die Embedding-Dimensionen wurden geändert.";
        }
        return null;
    }

    private static Map<Long, ArticleEmbedding> byId(List<ArticleEmbedding> list) {
        return list.stream().collect(Collectors.toMap(ArticleEmbedding::getArticleId, Function.identity()));
    }
}
