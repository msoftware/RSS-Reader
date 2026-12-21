package de.example.reader.web.dto;

import de.example.reader.domain.Article;
import de.example.reader.domain.ArticleOrigin;

import java.time.Instant;
import java.util.List;

/** Ein Artikel mit vollem, bereinigtem Inhalt. */
public record ArticleDto(
        Long id,
        Long feedId,
        String feedTitle,
        String title,
        String link,
        String author,
        String summary,
        String content,
        String imageUrl,
        Instant publishedAt,
        boolean read,
        boolean starred,
        Instant starredAt,
        boolean hidden,
        Integer readingTimeMinutes,
        Integer videoDurationSeconds,
        ArticleOrigin origin,
        boolean fetchFailed,
        List<Long> saveFolderIds,
        ArticleClusterDto cluster) {

    public static ArticleDto of(Article a, List<Long> saveFolderIds) {
        return of(a, saveFolderIds, null);
    }

    public static ArticleDto of(Article a, List<Long> saveFolderIds, ArticleClusterDto cluster) {
        return new ArticleDto(a.getId(), a.getFeedId(), a.getFeedTitle(), a.getTitle(), a.getLink(), a.getAuthor(),
                a.getSummary(), a.getContent(), a.getImageUrl(), a.getPublishedAt(), a.isRead(), a.isStarred(),
                a.getStarredAt(), a.isHidden(), a.getReadingTimeMinutes(), a.getVideoDurationSeconds(), a.getOrigin(), a.isFetchFailed(),
                saveFolderIds, cluster);
    }
}
