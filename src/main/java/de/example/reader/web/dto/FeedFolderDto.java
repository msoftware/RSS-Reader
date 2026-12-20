package de.example.reader.web.dto;

import de.example.reader.domain.FeedFolder;

import java.util.List;

public record FeedFolderDto(Long id, String name, int position, long unreadCount, List<FeedDto> feeds) {

    public static FeedFolderDto of(FeedFolder folder) {
        return new FeedFolderDto(folder.getId(), folder.getName(), folder.getPosition(), 0, List.of());
    }
}
