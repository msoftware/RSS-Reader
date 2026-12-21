package de.example.reader.web.dto;

import de.example.reader.domain.Feed;
import de.example.reader.domain.SourceType;

import java.time.Instant;

public record FeedDto(
        Long id,
        String title,
        String customTitle,
        String feedUrl,
        String siteUrl,
        String faviconUrl,
        Long folderId,
        int position,
        long unreadCount,
        String lastError,
        int errorCount,
        Instant lastFetchedAt,
        Instant lastSuccessAt,
        boolean notifyOnNew,
        SourceType sourceType,
        boolean paused) {

    public static FeedDto of(Feed feed, long unreadCount, boolean notifyOnNew) {
        return new FeedDto(feed.getId(), feed.getDisplayTitle(), feed.getCustomTitle(), feed.getFeedUrl(),
                feed.getSiteUrl(), feed.getFaviconUrl(), feed.getFolderId(), feed.getPosition(), unreadCount,
                feed.getLastError(), feed.getErrorCount(), feed.getLastFetchedAt(), feed.getLastSuccessAt(),
                notifyOnNew, feed.getSourceType(), feed.isPaused());
    }
}
