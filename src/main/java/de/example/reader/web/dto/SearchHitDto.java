package de.example.reader.web.dto;

import de.example.reader.repository.ArticleRow;

import java.time.Instant;
import java.util.List;

/**
 * Suchtreffer: Felder wie in Listen, dazu Hervorhebungen. {@code titleHighlight} und
 * {@code summaryHighlight} sind HTML-kodiert, Fundstellen stehen in {@code <mark>}.
 */
public record SearchHitDto(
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
        List<Long> saveFolderIds,
        String titleHighlight,
        String summaryHighlight) {

    public static SearchHitDto of(ArticleRow a, List<Long> saveFolderIds, String titleHighlight, String summaryHighlight) {
        return new SearchHitDto(a.id(), a.feedId(), a.feedTitle(), a.title(), a.link(), a.author(), a.summary(),
                a.imageUrl(), a.publishedAt(), a.read(), a.starred(), saveFolderIds, titleHighlight, summaryHighlight);
    }
}
