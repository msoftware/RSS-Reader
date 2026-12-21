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
        Integer size,
        String mode) {

    public static final String FULLTEXT = "fulltext";
    /** Volltext und Vektoren kombiniert (FA-K.5). */
    public static final String HYBRID = "hybrid";

    public SearchQuery(String q, Long feedId, Long feedFolderId, boolean unreadOnly, boolean starred, String sort,
                       Integer page, Integer size) {
        this(q, feedId, feedFolderId, unreadOnly, starred, sort, page, size, FULLTEXT);
    }
}
