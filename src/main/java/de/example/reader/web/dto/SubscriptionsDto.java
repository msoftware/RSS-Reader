package de.example.reader.web.dto;

import java.util.List;

/** Baum für die Seitenleiste (FA-3.1). */
public record SubscriptionsDto(
        long totalUnread,
        long starredCount,
        long pagesUnread,
        List<SaveFolderDto> saveFolders,
        List<FeedFolderDto> folders,
        List<FeedDto> feeds) {
}
