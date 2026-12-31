package de.example.reader.search;

import de.example.reader.domain.Article;
import de.example.reader.domain.ArticleEmbedding;
import jakarta.annotation.PreDestroy;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.hibernate.search.mapper.orm.Search;
import org.hibernate.search.mapper.orm.session.SearchSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Hält den Suchindex aktuell, wenn Artikel per Massen-Update oder -Löschung geändert werden,
 * die Hibernate Search nicht selbst bemerkt.
 */
@Service
public class IndexSyncService {

    private static final Logger log = LoggerFactory.getLogger(IndexSyncService.class);
    private static final int BATCH = 200;

    @PersistenceContext
    private EntityManager em;

    private final TransactionTemplate tx;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "index-sync");
        t.setDaemon(true);
        return t;
    });

    public IndexSyncService(PlatformTransactionManager transactionManager) {
        this.tx = new TransactionTemplate(transactionManager);
    }

    /** Entfernt Artikel (und ihre Vektoren) aus dem Index, sobald die aktuelle Transaktion erfolgreich endet. */
    public void purge(Collection<Long> articleIds) {
        if (articleIds.isEmpty()) {
            return;
        }
        SearchSession session = Search.session(em);
        for (Long id : articleIds) {
            session.indexingPlan().purge(Article.class, id, null);
            // Vektoren werden per Fremdschlüssel mitgelöscht; ihr Indexeintrag muss auch weg
            session.indexingPlan().purge(ArticleEmbedding.class, id, null);
        }
    }

    /** Indiziert Artikel neu, nach dem Commit der aktuellen Transaktion und im Hintergrund. */
    public void reindexAfterCommit(Collection<Long> articleIds) {
        if (articleIds.isEmpty()) {
            return;
        }
        List<Long> ids = List.copyOf(articleIds);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    executor.submit(() -> reindexNow(ids));
                }
            });
        } else {
            executor.submit(() -> reindexNow(ids));
        }
    }

    void reindexNow(List<Long> ids) {
        for (int i = 0; i < ids.size(); i += BATCH) {
            List<Long> batch = new ArrayList<>(ids.subList(i, Math.min(ids.size(), i + BATCH)));
            try {
                tx.executeWithoutResult(status -> {
                    SearchSession session = Search.session(em);
                    em.createQuery("select a from Article a left join fetch a.feed where a.id in :ids", Article.class)
                            .setParameter("ids", batch)
                            .getResultList()
                            .forEach(a -> session.indexingPlan().addOrUpdate(a));
                });
            } catch (RuntimeException e) {
                // Die übrigen Blöcke trotzdem indizieren
                log.warn("Neuindizierung von {} Artikeln fehlgeschlagen", batch.size(), e);
            }
        }
    }

    @PreDestroy
    void shutdown() {
        executor.shutdown();
    }
}
