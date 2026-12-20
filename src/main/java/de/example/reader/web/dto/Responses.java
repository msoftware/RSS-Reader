package de.example.reader.web.dto;

import java.time.Instant;
import java.util.List;

/** Kleine Antwort-Records der REST-API. */
public final class Responses {

    private Responses() {
    }

    public record Updated(int updated) {
    }

    public record StarState(Long id, boolean starred, Instant starredAt) {
    }

    public record SaveFolderIds(Long articleId, List<Long> saveFolderIds) {
    }

    public record Refresh(Long feedId, String status, int newArticles, String error, FeedDto feed) {
    }
}
