package de.example.reader.web.dto;

import de.example.reader.ai.AiText;
import de.example.reader.ai.LanguageGuess;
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
        ArticleClusterDto cluster,
        /* Erkannte Sprache (ISO 639-1) für „Übersetzen“ und „Vorlesen“ (FA-K.12, FA-K.13), sonst null */
        String language,
        /* Transkript-Zusammenfassung, wenn der Artikel ein YouTube-Video ist, sonst null */
        VideoDto video) {

    public static ArticleDto of(Article a, List<Long> saveFolderIds) {
        return of(a, saveFolderIds, null);
    }

    public static ArticleDto of(Article a, List<Long> saveFolderIds, ArticleClusterDto cluster) {
        return of(a, saveFolderIds, cluster, null);
    }

    public static ArticleDto of(Article a, List<Long> saveFolderIds, ArticleClusterDto cluster, VideoDto video) {
        return new ArticleDto(a.getId(), a.getFeedId(), a.getFeedTitle(), a.getTitle(), a.getLink(), a.getAuthor(),
                a.getSummary(), a.getContent(), a.getImageUrl(), a.getPublishedAt(), a.isRead(), a.isStarred(),
                a.getStarredAt(), a.isHidden(), a.getReadingTimeMinutes(), a.getVideoDurationSeconds(), a.getOrigin(), a.isFetchFailed(),
                saveFolderIds, cluster, language(a), video);
    }

    private static String language(Article a) {
        String text = AiText.plain(a.getContent());
        if (text.length() < 200) {
            text = (a.getTitle() == null ? "" : a.getTitle()) + " " + AiText.plain(a.getSummary()) + " " + text;
        }
        return LanguageGuess.detect(text);
    }
}
