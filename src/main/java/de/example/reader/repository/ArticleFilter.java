package de.example.reader.repository;

import java.time.Instant;

/**
 * Filter und Position für Artikellisten.
 *
 * @param feedId       nur Artikel dieses Abos
 * @param feedFolderId nur Artikel der Abos in diesem Feed-Ordner
 * @param saveFolderId nur Artikel in diesem Speicherordner (sortiert nach {@code savedAt})
 * @param starred      nur Artikel mit Stern (sortiert nach {@code starredAt})
 * @param pages        nur gespeicherte Seiten (sortiert nach {@code fetchedAt}, FA-E.4.3)
 * @param unreadOnly   nur ungelesene (gilt nicht für Stern- und Speicherordner-Listen)
 * @param oldestFirst  aufsteigend statt absteigend sortieren
 * @param includeHidden auch von Regeln ausgeblendete Artikel (FA-E.2.3)
 * @param collapseClusters Dubletten ausblenden, deren Leitartikel in derselben Ansicht steht (FA-K.4)
 * @param relevance    nach „Wichtig für dich“ sortieren (FA-K.9); Artikel ohne Score zuletzt
 * @param cursorScore  Score des letzten Eintrags der vorigen Seite bei {@code relevance}
 * @param cursorKey    Sortierwert des letzten Eintrags der vorigen Seite
 * @param cursorId     ID des letzten Eintrags der vorigen Seite
 * @param limit        Anzahl Einträge
 */
public record ArticleFilter(
        Long feedId,
        Long feedFolderId,
        Long saveFolderId,
        boolean starred,
        boolean pages,
        boolean unreadOnly,
        boolean oldestFirst,
        boolean includeHidden,
        boolean collapseClusters,
        boolean relevance,
        Double cursorScore,
        Instant cursorKey,
        Long cursorId,
        int limit) {

    public boolean isCollectionView() {
        return saveFolderId != null || starred || pages;
    }
}
