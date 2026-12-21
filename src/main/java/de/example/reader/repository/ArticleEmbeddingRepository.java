package de.example.reader.repository;

import de.example.reader.domain.ArticleEmbedding;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface ArticleEmbeddingRepository extends JpaRepository<ArticleEmbedding, Long> {

    /** Artikel ohne passenden Vektor, neueste zuerst (FA-K.2). */
    @Query("""
            select a.id from Article a where not exists (
                select 1 from ArticleEmbedding e where e.articleId = a.id and e.model = :model and e.dimensions = :dimensions)
            order by a.fetchedAt desc, a.id desc
            """)
    List<Long> findMissing(@Param("model") String model, @Param("dimensions") int dimensions, Pageable page);

    @Query("""
            select count(a) from Article a where not exists (
                select 1 from ArticleEmbedding e where e.articleId = a.id and e.model = :model and e.dimensions = :dimensions)
            """)
    long countMissing(@Param("model") String model, @Param("dimensions") int dimensions);

    @Query("select e from ArticleEmbedding e where e.articleId in :ids and e.model = :model and e.dimensions = :dimensions")
    List<ArticleEmbedding> findCurrent(@Param("ids") Collection<Long> ids, @Param("model") String model,
                                       @Param("dimensions") int dimensions);

    /** Vektoren des aktuellen Modells seitenweise nach Artikel-ID, z. B. zum Neuberechnen aller Scores. */
    @Query("""
            select e from ArticleEmbedding e where e.articleId > :after and e.model = :model
            and e.dimensions = :dimensions order by e.articleId""")
    List<ArticleEmbedding> findPageAfter(@Param("after") long after, @Param("model") String model,
                                         @Param("dimensions") int dimensions, Limit limit);
}
