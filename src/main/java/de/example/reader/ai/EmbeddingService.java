package de.example.reader.ai;

import de.example.reader.domain.Article;
import de.example.reader.domain.ArticleEmbedding;
import de.example.reader.repository.ArticleEmbeddingRepository;
import de.example.reader.repository.ArticleRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Berechnet im Hintergrund Vektoren für alle Artikel ohne passenden Vektor, neueste zuerst und bis zu
 * 32 je Anfrage (FA-K.2). Nach einem Modellwechsel werden so alle Vektoren neu berechnet.
 */
@Service
public class EmbeddingService {

    /** Fortschritt für die Statusanzeige. */
    public record Progress(long done, long total, boolean running, String error) {
    }

    public static final int BATCH = 32;
    static final int MAX_BATCHES_PER_RUN = 50;
    private static final Logger log = LoggerFactory.getLogger(EmbeddingService.class);

    private final AiGateway gateway;
    private final ArticleRepository articles;
    private final ArticleEmbeddingRepository embeddings;
    private final ClusterService clusters;
    private final RankingService ranking;
    private final VectorIndex index;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final AtomicBoolean running = new AtomicBoolean();
    private volatile String lastError;

    public EmbeddingService(AiGateway gateway, ArticleRepository articles, ArticleEmbeddingRepository embeddings,
                            ClusterService clusters, RankingService ranking, VectorIndex index, TransactionTemplate tx,
                            Clock clock) {
        this.gateway = gateway;
        this.articles = articles;
        this.embeddings = embeddings;
        this.clusters = clusters;
        this.ranking = ranking;
        this.index = index;
        this.tx = tx;
        this.clock = clock;
    }

    /** Ein Durchlauf; liefert die Anzahl neu berechneter Vektoren. Läuft nie doppelt. */
    public int runOnce() {
        if (!running.compareAndSet(false, true)) {
            return 0;
        }
        try {
            return run();
        } finally {
            running.set(false);
        }
    }

    private int run() {
        AiSettings s = gateway.settings();
        if (gateway.availability(s).embeddingReason() != null) {
            return 0;
        }
        int total = 0;
        for (int batch = 0; batch < MAX_BATCHES_PER_RUN; batch++) {
            List<Long> ids = embeddings.findMissing(s.embeddingModel(), s.embeddingDimensions(), PageRequest.of(0, BATCH));
            if (ids.isEmpty()) {
                break;
            }
            List<Article> batchArticles = tx.execute(status -> {
                Map<Long, Article> byId = articles.findAllById(ids).stream()
                        .collect(Collectors.toMap(Article::getId, Function.identity()));
                List<Article> ordered = ids.stream().map(byId::get).filter(a -> a != null).toList();
                ordered.forEach(a -> a.getContent()); // Inhalt noch in der Transaktion laden
                return ordered;
            });
            if (batchArticles == null || batchArticles.isEmpty()) {
                break;
            }
            List<float[]> vectors;
            try {
                vectors = gateway.embed(s, batchArticles.stream().map(AiText::forEmbedding).toList()).vectors();
            } catch (AiException e) {
                lastError = e.getMessage();
                log.info("Embeddings unterbrochen: {}", e.getMessage());
                return total;
            }
            int length = vectors.getFirst().length;
            if (length != s.embeddingDimensions()) {
                lastError = "Das Modell liefert Vektoren der Länge " + length + " statt " + s.embeddingDimensions()
                        + ". Bitte die Embedding-Dimensionen in den KI-Einstellungen auf " + length + " setzen.";
                log.warn(lastError);
                return total;
            }
            List<Long> saved = save(s, batchArticles, vectors);
            lastError = null;
            total += saved.size();
            if (s.features().duplicates() && s.embeddingDimensions() == index.dimension()) {
                clusters.detect(saved);
            }
            // FA-K.9: neue Artikel bekommen ihren Score, sobald das Embedding da ist
            ranking.score(saved);
        }
        if (total > 0) {
            log.debug("{} Vektoren berechnet", total);
        }
        return total;
    }

    private List<Long> save(AiSettings s, List<Article> batch, List<float[]> vectors) {
        Instant now = clock.instant();
        return tx.execute(status -> {
            List<Long> saved = new ArrayList<>();
            Map<Long, ArticleEmbedding> existing = embeddings.findAllById(batch.stream().map(Article::getId).toList())
                    .stream().collect(Collectors.toMap(ArticleEmbedding::getArticleId, Function.identity()));
            for (int i = 0; i < batch.size(); i++) {
                Article a = batch.get(i);
                float[] vector = AiText.normalize(vectors.get(i));
                ArticleEmbedding e = existing.get(a.getId());
                if (e == null) {
                    embeddings.save(new ArticleEmbedding(a.getId(), a.getFeedId(), a.getPublishedAt(),
                            s.embeddingModel(), vector, now));
                } else {
                    e.replace(a.getFeedId(), a.getPublishedAt(), s.embeddingModel(), vector, now);
                }
                saved.add(a.getId());
            }
            return saved;
        });
    }

    public Progress progress(AiSettings s) {
        if (s.embeddingModel() == null) {
            return new Progress(0, 0, false, null);
        }
        long total = articles.count();
        long missing = embeddings.countMissing(s.embeddingModel(), s.embeddingDimensions());
        return new Progress(total - missing, total, running.get(), lastError);
    }
}
