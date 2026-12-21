package de.example.reader.ai;

import de.example.reader.domain.ArticleEmbedding;
import de.example.reader.search.VectorMappingConfigurer;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.hibernate.search.engine.search.predicate.dsl.BooleanPredicateClausesStep;
import org.hibernate.search.engine.search.predicate.dsl.KnnPredicateOptionsStep;
import org.hibernate.search.mapper.orm.Search;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

/** Nächste Nachbarn im Vektorindex über das {@code knn}-Prädikat von Hibernate Search (FA-K.2). */
@Service
public class VectorIndex {

    /**
     * Einschränkungen der Suche; {@code null} = keine.
     *
     * @param feedIds      nur diese Abos
     * @param excludeFeedId nicht dieses Abo (Dubletten kommen aus anderen Abos)
     * @param excludeId    nicht dieser Artikel
     */
    public record Filter(Collection<Long> feedIds, Long excludeFeedId, Long excludeId, Instant from, Instant to) {
        public static final Filter NONE = new Filter(null, null, null, null, null);

        boolean isEmpty() {
            return feedIds == null && excludeFeedId == null && excludeId == null && from == null && to == null;
        }
    }

    /** Treffer mit Kosinus-Ähnlichkeit (die Vektoren sind normiert). */
    public record Hit(Long articleId, double similarity) {
    }

    @PersistenceContext
    private EntityManager em;

    private final VectorMappingConfigurer mapping;

    public VectorIndex(VectorMappingConfigurer mapping) {
        this.mapping = mapping;
    }

    /** Dimension des Index seit dem Start. */
    public int dimension() {
        return mapping.dimension();
    }

    /** Artikel-IDs der {@code k} nächsten Vektoren, ähnlichste zuerst. */
    @Transactional(readOnly = true)
    public List<Long> nearest(float[] vector, int k, Filter filter) {
        return nearestHits(vector, k, filter).stream().map(Hit::articleId).toList();
    }

    /**
     * Die {@code k} nächsten Vektoren mit Ähnlichkeit, ähnlichste zuerst. Lucene bewertet bei DOT_PRODUCT
     * mit {@code (1 + dot) / 2}; daraus wird die Ähnlichkeit zurückgerechnet.
     */
    @Transactional(readOnly = true)
    public List<Hit> nearestHits(float[] vector, int k, Filter filter) {
        if (vector.length != mapping.dimension()) {
            return List.of();
        }
        return Search.session(em).search(ArticleEmbedding.class)
                .select(f -> f.composite().from(f.id(Long.class), f.score())
                        .as((id, score) -> new Hit(id, 2.0 * score - 1.0)))
                .where(f -> {
                    KnnPredicateOptionsStep<?> knn = f.knn(k).field(VectorMappingConfigurer.VECTOR_FIELD).matching(vector);
                    if (!filter.isEmpty()) {
                        BooleanPredicateClausesStep<?, ?> bool = f.bool().must(f.matchAll());
                        if (filter.feedIds() != null) {
                            bool.must(f.terms().field("feedId").matchingAny(filter.feedIds()));
                        }
                        if (filter.excludeFeedId() != null) {
                            bool.mustNot(f.match().field("feedId").matching(filter.excludeFeedId()));
                        }
                        if (filter.excludeId() != null) {
                            bool.mustNot(f.id().matching(filter.excludeId()));
                        }
                        if (filter.from() != null || filter.to() != null) {
                            bool.must(f.range().field("publishedAt").between(filter.from(), filter.to()));
                        }
                        knn.filter(bool);
                    }
                    return knn;
                })
                .fetchHits(k);
    }
}
