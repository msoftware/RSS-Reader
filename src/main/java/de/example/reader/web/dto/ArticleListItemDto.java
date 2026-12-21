package de.example.reader.web.dto;

import de.example.reader.domain.ArticleOrigin;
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
        ArticleOrigin origin,
        boolean fetchFailed,
        List<Long> saveFolderIds,
        ArticleClusterDto cluster) {

    public static ArticleListItemDto of(ArticleRow row, List<Long> saveFolderIds) {
        return of(row, saveFolderIds, null);
    }

    public static ArticleListItemDto of(ArticleRow row, List<Long> saveFolderIds, ArticleClusterDto cluster) {
        return new ArticleListItemDto(row.id(), row.feedId(), row.feedTitle(), row.title(), row.link(), row.author(),
                row.summary(), row.imageUrl(), row.publishedAt(), row.read(), row.starred(), row.hidden(),
                row.readingTimeMinutes(), row.videoDurationSeconds(), row.origin(), row.fetchFailed(), saveFolderIds, cluster);
    }
}
