package de.example.reader.web.dto;

import de.example.reader.repository.ArticleRow;

import java.time.Instant;
import java.util.List;

/** Artikel in Listen, ohne vollen Inhalt. */
public record ArticleListItemDto(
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
        List<Long> saveFolderIds) {

    public static ArticleListItemDto of(ArticleRow row, List<Long> saveFolderIds) {
        return new ArticleListItemDto(row.id(), row.feedId(), row.feedTitle(), row.title(), row.link(), row.author(),
                row.summary(), row.imageUrl(), row.publishedAt(), row.read(), row.starred(), row.hidden(),
                row.readingTimeMinutes(), row.videoDurationSeconds(), saveFolderIds);
    }
}
