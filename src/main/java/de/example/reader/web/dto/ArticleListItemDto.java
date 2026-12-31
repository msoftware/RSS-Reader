package de.example.reader.web.dto;

import de.example.reader.domain.ArticleOrigin;
import de.example.reader.fetch.TextUtils;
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
        ArticleClusterDto cluster,
        /* true: summary ist die Zusammenfassung des Video-Transkripts */
        boolean videoSummary) {

    public static ArticleListItemDto of(ArticleRow row, List<Long> saveFolderIds) {
        return of(row, saveFolderIds, null);
    }

    public static ArticleListItemDto of(ArticleRow row, List<Long> saveFolderIds, ArticleClusterDto cluster) {
        return of(row, saveFolderIds, cluster, null);
    }

    /** Mit {@code videoSummary} ersetzt die Zusammenfassung des Videos den Anrisstext. */
    public static ArticleListItemDto of(ArticleRow row, List<Long> saveFolderIds, ArticleClusterDto cluster,
                                        String videoSummary) {
        String summary = videoSummary == null ? row.summary() : teaser(videoSummary);
        return new ArticleListItemDto(row.id(), row.feedId(), row.feedTitle(), row.title(), row.link(), row.author(),
                summary, row.imageUrl(), row.publishedAt(), row.read(), row.starred(), row.hidden(),
                row.readingTimeMinutes(), row.videoDurationSeconds(), row.origin(), row.fetchFailed(), saveFolderIds, cluster,
                videoSummary != null);
    }

    /** Kernpunkte als Fließtext: ohne Spiegelstriche und Fettschrift, getrennt durch „ · “. */
    static String teaser(String summary) {
        StringBuilder sb = new StringBuilder();
        for (String line : summary.split("\\R")) {
            // Fettschrift zuerst, sonst gilt das erste Sternchen von „**Punkt**“ als Spiegelstrich
            String text = line.replace("**", "").strip().replaceFirst("^(?:[-*]\\s+|•\\s*)", "").strip();
            if (!text.isEmpty()) {
                sb.append(sb.isEmpty() ? "" : " · ").append(text);
            }
        }
        return TextUtils.truncateAtWord(sb.toString(), 500);
    }
}
