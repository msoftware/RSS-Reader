package de.example.reader.search;

/** Parameter von {@code GET /api/search}. */
public record SearchQuery(
        String q,
        Long feedId,
        Long feedFolderId,
        boolean unreadOnly,
        boolean starred,
        String sort,
        Integer page,
        Integer size) {
}
