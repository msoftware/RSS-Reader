package de.example.reader.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

/**
 * Lesesignale (FA-K.9), je Artikel und Art höchstens einmal. Ohne eigene Entität, weil nur gesammelt und für
 * das Training ausgewertet wird.
 */
@Repository
public class ReadingSignalRepository {

    /** Bezeichnung eines Artikels für das Training: {@code positive}, wenn er ein positives Signal hat. */
    public record Label(Long articleId, boolean positive) {
    }

    @PersistenceContext
    private EntityManager em;

    /** Speichert Signale für vorhandene Artikel; vorhandene bleiben unverändert. Braucht eine Transaktion. */
    public int add(Collection<Long> articleIds, String type, Instant now) {
        if (articleIds.isEmpty()) {
            return 0;
        }
        return em.createNativeQuery("""
                        merge into reading_signal t
                        using (select id as article_id from article where id in (:ids)) s
                        on t.article_id = s.article_id and t.signal_type = :type
                        when not matched then insert (article_id, signal_type, created_at)
                            values (s.article_id, :type, :now)
                        """)
                .setParameter("ids", articleIds)
                .setParameter("type", type)
                .setParameter("now", now)
                .executeUpdate();
    }

    /** Je Artikel mit Signal: positiv, wenn mindestens ein Signal außer „überscrollt“ vorliegt. */
    public List<Label> labels() {
        List<?> rows = em.createNativeQuery("""
                        select article_id, max(case when signal_type <> 'SKIPPED' then 1 else 0 end)
                        from reading_signal group by article_id
                        """)
                .getResultList();
        return rows.stream().map(r -> {
            Object[] row = (Object[]) r;
            return new Label(((Number) row[0]).longValue(), ((Number) row[1]).intValue() == 1);
        }).toList();
    }
}
