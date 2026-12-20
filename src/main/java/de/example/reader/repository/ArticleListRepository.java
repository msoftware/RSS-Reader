package de.example.reader.repository;

import java.time.Instant;
import java.util.List;

/** Dynamische Abfragen für Artikellisten mit Cursor-Paginierung. */
public interface ArticleListRepository {

    List<ArticleRow> findRows(ArticleFilter filter);

    /** IDs ungelesener Artikel der Ansicht, die bis {@code before} abgerufen wurden (FA-4.7). */
    List<Long> findUnreadIds(Long feedId, Long feedFolderId, Instant before);
}
