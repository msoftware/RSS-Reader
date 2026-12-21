package de.example.reader.web.dto;

import de.example.reader.process.ScraperConfig;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

/** Request-Bodies der REST-API. */
public final class Requests {

    private Requests() {
    }

    /** Mit {@code scraper} entsteht ein Web-Feed für eine Seite ohne RSS (FA-E.5.1). */
    /** Mit {@code excludeShorts} wird ein YouTube-Kanal ohne Shorts abonniert. */
    public record CreateFeed(@NotBlank(message = "Bitte eine Adresse angeben.") String url, Long folderId,
                             ScraperConfig scraper, Boolean excludeShorts) {
    }

    public record WebPreview(@NotBlank(message = "Bitte eine Adresse angeben.") String url, ScraperConfig scraper) {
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

    /** „Seite speichern“ (FA-E.4.1); {@code title} gilt, falls die Seite sich nicht laden lässt. */
    public record SavePage(@NotBlank(message = "Bitte eine Adresse angeben.") String url,
                           @Size(max = 1000, message = "Der Titel darf höchstens 1000 Zeichen lang sein.") String title,
                           List<Long> saveFolderIds) {
    }

    /** Digest für eine Ansicht (FA-K.8); {@code since}: yesterday, 3d oder 7d. */
    public record Digest(Long feedId, Long feedFolderId, String since) {
    }

    /** Frage an die eigenen Artikel (FA-K.10). */
    public record Ask(String question) {
    }

    /** Lesesignale, gebündelt wie FA-4.4 (FA-K.9). */
    public record Signals(List<Signal> signals) {
    }

    public record Signal(Long articleId, String type) {
    }
}
