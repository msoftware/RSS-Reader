package de.example.reader.fetch;

import java.time.Instant;
import java.util.List;

/**
 * Ein geparster Artikel, Inhalt bereits bereinigt.
 *
 * @param guid        guid/id aus dem Feed, sonst Link, sonst SHA-256 aus Titel und Datum
 * @param summary     Klartext, höchstens 500 Zeichen
 */
public record ParsedEntry(
        String guid,
        String link,
        String title,
        String author,
        String content,
        String summary,
        String imageUrl,
        Instant publishedAt,
        List<String> categories,
        Integer videoDurationSeconds) {

    public ParsedEntry {
        categories = categories == null ? List.of() : List.copyOf(categories);
    }
}
