package de.example.reader.search;

import de.example.reader.domain.Article;
import de.example.reader.domain.ArticleEmbedding;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.search.mapper.orm.Search;
import org.hibernate.search.mapper.orm.mapping.SearchMapping;
import org.hibernate.search.mapper.orm.session.SearchSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import jakarta.persistence.EntityManager;

/**
 * Baut den Suchindex beim Start im Hintergrund mit dem MassIndexer auf, wenn er fehlt oder
 * nicht zur Datenbank passt (FA-7.6). Die Anwendung ist währenddessen bedienbar.
 */
@Component
public class IndexInitializer {

    private static final Logger log = LoggerFactory.getLogger(IndexInitializer.class);

    private final EntityManagerFactory emf;
    private volatile boolean indexing;

    public IndexInitializer(EntityManagerFactory emf) {
        this.emf = emf;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        long dbCount;
        long indexCount;
        try (EntityManager em = emf.createEntityManager()) {
            dbCount = em.createQuery("select count(a) from Article a", Long.class).getSingleResult();
            SearchSession session = Search.session(em);
            indexCount = session.search(Article.class).where(f -> f.matchAll()).fetchTotalHitCount();
        }
        if (dbCount != indexCount) {
            log.info("Suchindex unvollständig ({} von {} Artikeln), baue ihn im Hintergrund neu auf", indexCount, dbCount);
            rebuild();
        }
        rebuildVectorsIfNeeded();
    }

    /** Der Vektorindex heißt nach seiner Dimension und ist nach einem Wechsel leer (FA-K.2). */
    private void rebuildVectorsIfNeeded() {
        long dbCount;
        long indexCount;
        try (EntityManager em = emf.createEntityManager()) {
            dbCount = em.createQuery("select count(e) from ArticleEmbedding e", Long.class).getSingleResult();
            indexCount = Search.session(em).search(ArticleEmbedding.class).where(f -> f.matchAll()).fetchTotalHitCount();
        }
        if (dbCount == indexCount) {
            return;
        }
        log.info("Vektorindex unvollständig ({} von {} Vektoren), baue ihn im Hintergrund neu auf", indexCount, dbCount);
        Search.mapping(emf).scope(ArticleEmbedding.class).massIndexer()
                .threadsToLoadObjects(1)
                .batchSizeToLoadObjects(100)
                .start()
                .whenComplete((ignored, error) -> {
                    if (error != null) {
                        log.error("Aufbau des Vektorindex fehlgeschlagen", error);
                    }
                });
    }

    public void rebuild() {
        indexing = true;
        SearchMapping mapping = Search.mapping(emf);
        mapping.scope(Article.class).massIndexer()
                .threadsToLoadObjects(2)
                .batchSizeToLoadObjects(100)
                .start()
                .whenComplete((ignored, error) -> {
                    indexing = false;
                    if (error != null) {
                        log.error("Aufbau des Suchindex fehlgeschlagen", error);
                    } else {
                        log.info("Suchindex aufgebaut");
                    }
                });
    }

    public boolean isIndexing() {
        return indexing;
    }
}
