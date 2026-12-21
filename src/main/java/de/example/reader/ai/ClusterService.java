package de.example.reader.ai;

import de.example.reader.domain.Article;
import de.example.reader.domain.ArticleCluster;
import de.example.reader.domain.ArticleEmbedding;
import de.example.reader.repository.ArticleClusterRepository;
import de.example.reader.repository.ArticleEmbeddingRepository;
import de.example.reader.repository.ArticleRepository;
import de.example.reader.repository.ClusterMember;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Bündelt dieselbe Meldung aus verschiedenen Abos (FA-K.4): Kosinus-Ähnlichkeit ab der eingestellten
 * Schwelle innerhalb von 48 Stunden. Der älteste Artikel führt den Cluster an.
 */
@Service
public class ClusterService {

    /** Cluster eines Artikels mit den anderen Artikeln darin. */
    public record ClusterInfo(Long id, Long leadId, List<ClusterMember> others) {
    }

    static final Duration WINDOW = Duration.ofHours(48);
    static final int CANDIDATES = 10;

    private final ArticleRepository articles;
    private final ArticleEmbeddingRepository embeddings;
    private final ArticleClusterRepository clusters;
    private final VectorIndex index;
    private final AiSettingsService settings;
    private final TransactionTemplate tx;
    private final Clock clock;

    public ClusterService(ArticleRepository articles, ArticleEmbeddingRepository embeddings,
                          ArticleClusterRepository clusters, VectorIndex index, AiSettingsService settings,
                          TransactionTemplate tx, Clock clock) {
        this.articles = articles;
        this.embeddings = embeddings;
        this.clusters = clusters;
        this.index = index;
        this.settings = settings;
        this.tx = tx;
        this.clock = clock;
    }

    /** Sucht für frisch berechnete Vektoren Dubletten; jeder Artikel in eigener Transaktion. */
    public void detect(Collection<Long> articleIds) {
        AiSettings s = settings.get();
        List<ArticleEmbedding> own = embeddings.findCurrent(articleIds, s.embeddingModel(), s.embeddingDimensions());
        own.sort(Comparator.comparing(ArticleEmbedding::getPublishedAt).thenComparing(ArticleEmbedding::getArticleId));
        for (ArticleEmbedding e : own) {
            if (e.getFeedId() != null) {
                tx.executeWithoutResult(status -> detectOne(e, s));
            }
        }
    }

    private void detectOne(ArticleEmbedding e, AiSettings s) {
        Article article = articles.findById(e.getArticleId()).orElse(null);
        if (article == null || article.getClusterId() != null || article.getFeed() == null) {
            return;
        }
        List<Long> nearest = index.nearest(e.getVector(), CANDIDATES, new VectorIndex.Filter(null, e.getFeedId(),
                e.getArticleId(), e.getPublishedAt().minus(WINDOW), e.getPublishedAt().plus(WINDOW)));
        if (nearest.isEmpty()) {
            return;
        }
        Map<Long, ArticleEmbedding> candidates = embeddings.findCurrent(nearest, s.embeddingModel(), s.embeddingDimensions())
                .stream().collect(Collectors.toMap(ArticleEmbedding::getArticleId, Function.identity()));
        List<ArticleEmbedding> matches = nearest.stream().map(candidates::get).filter(Objects::nonNull)
                .filter(c -> c.getFeedId() != null && !c.getFeedId().equals(e.getFeedId()))
                .filter(c -> AiText.dot(c.getVector(), e.getVector()) >= s.duplicateThreshold())
                .toList();
        for (ArticleEmbedding match : matches) {
            Article other = articles.findById(match.getArticleId()).orElse(null);
            if (other == null || other.getFeed() == null) {
                continue;
            }
            if (other.getClusterId() == null) {
                Article lead = older(article, other);
                ArticleCluster cluster = clusters.save(new ArticleCluster(lead.getId(), clock.instant()));
                article.setClusterId(cluster.getId());
                other.setClusterId(cluster.getId());
                return;
            }
            ArticleCluster cluster = clusters.findById(other.getClusterId()).orElse(null);
            if (cluster == null) {
                continue;
            }
            List<ClusterMember> members = clusters.findMembers(List.of(cluster.getId()));
            if (members.stream().anyMatch(m -> Objects.equals(m.feedId(), e.getFeedId()))) {
                continue; // je Abo höchstens ein Artikel im Cluster
            }
            article.setClusterId(cluster.getId());
            ClusterMember oldest = members.getFirst();
            if (article.getPublishedAt().isBefore(oldest.publishedAt())) {
                cluster.setLeadArticleId(article.getId());
            }
            return;
        }
    }

    private static Article older(Article a, Article b) {
        int cmp = a.getPublishedAt().compareTo(b.getPublishedAt());
        return cmp < 0 || cmp == 0 && a.getId() < b.getId() ? a : b;
    }

    /** Cluster der angegebenen Artikel, mit den jeweils anderen Artikeln darin. */
    public Map<Long, ClusterInfo> clustersOf(Collection<Long> articleIds) {
        if (articleIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, Long> clusterByArticle = new HashMap<>();
        for (Object[] row : clusters.findClusterIds(articleIds)) {
            clusterByArticle.put((Long) row[0], (Long) row[1]);
        }
        if (clusterByArticle.isEmpty()) {
            return Map.of();
        }
        Map<Long, List<ClusterMember>> members = clusters.findMembers(new ArrayList<>(clusterByArticle.values()).stream()
                        .distinct().toList()).stream()
                .collect(Collectors.groupingBy(ClusterMember::clusterId));
        Map<Long, Long> leads = clusters.findAllById(members.keySet()).stream()
                .collect(Collectors.toMap(ArticleCluster::getId, ArticleCluster::getLeadArticleId));
        Map<Long, ClusterInfo> result = new HashMap<>();
        clusterByArticle.forEach((articleId, clusterId) -> {
            List<ClusterMember> others = members.getOrDefault(clusterId, List.of()).stream()
                    .filter(m -> !m.id().equals(articleId)).toList();
            if (!others.isEmpty()) {
                result.put(articleId, new ClusterInfo(clusterId, leads.get(clusterId), others));
            }
        });
        return result;
    }
}
