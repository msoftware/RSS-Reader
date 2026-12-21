package de.example.reader.service;

/** Parameter von {@code GET /api/articles}. */
public record ArticleQuery(
        Long feedId,
        Long feedFolderId,
        Long saveFolderId,
        boolean starred,
        String origin,
        boolean unreadOnly,
        boolean includeHidden,
        String sort,
        String cursor,
        Integer size) {
}
