package de.example.reader.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

/** Request-Bodies der REST-API. */
public final class Requests {

    private Requests() {
    }

    public record CreateFeed(@NotBlank(message = "Bitte eine Adresse angeben.") String url, Long folderId) {
    }

    public record Name(@NotBlank(message = "Bitte einen Namen angeben.")
                       @Size(max = 100, message = "Der Name darf höchstens 100 Zeichen lang sein.") String name) {
    }

    public record Ids(@NotNull(message = "ids fehlt.") List<Long> ids) {
    }

    public record MarkRead(@NotNull(message = "ids fehlt.") List<Long> ids, Boolean read) {
    }

    public record MarkAllRead(Long feedId, Long feedFolderId, @NotNull(message = "before fehlt.") Instant before) {
    }

    public record FolderIds(@NotNull(message = "folderIds fehlt.") List<Long> folderIds) {
    }
}
