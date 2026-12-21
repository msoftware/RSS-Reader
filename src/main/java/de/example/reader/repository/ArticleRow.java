package de.example.reader.repository;

import de.example.reader.domain.ArticleOrigin;

import java.time.Instant;

/** Artikel für Listen, ohne den vollen Inhalt. {@code sortKey} ist der Wert, nach dem die Liste sortiert ist. */
public record ArticleRow(
        Long id,
        Long feedId,
        String feedTitle,
        String title,
        String link,
        String author,
        String summary,
        String imageUrl,
        Instant publishedAt,
        boolean read,
        boolean starred,
        boolean hidden,
        Integer readingTimeMinutes,
        Integer videoDurationSeconds,
        ArticleOrigin origin,
        boolean fetchFailed,
        Instant sortKey,
        /* Score für „Wichtig für dich“ (FA-K.9), sonst null */
        Double rankScore) {
}
