package de.example.reader.fetch;

import java.util.List;

/** Ein geparster Feed mit seinen Artikeln. */
public record ParsedFeed(
        String title,
        String siteUrl,
        String description,
        String faviconUrl,
        List<ParsedEntry> entries) {
}
