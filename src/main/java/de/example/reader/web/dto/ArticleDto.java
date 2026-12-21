package de.example.reader.web.dto;

import de.example.reader.domain.Article;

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
        List<Long> saveFolderIds) {

    public static ArticleDto of(Article a, List<Long> saveFolderIds) {
        return new ArticleDto(a.getId(), a.getFeedId(), a.getFeedTitle(), a.getTitle(), a.getLink(), a.getAuthor(),
                a.getSummary(), a.getContent(), a.getImageUrl(), a.getPublishedAt(), a.isRead(), a.isStarred(),
                a.getStarredAt(), a.isHidden(), a.getReadingTimeMinutes(), a.getVideoDurationSeconds(), saveFolderIds);
    }
}
