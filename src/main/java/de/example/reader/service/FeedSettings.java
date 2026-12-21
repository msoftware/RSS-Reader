package de.example.reader.service;

import de.example.reader.domain.SourceType;
import de.example.reader.process.RewriteRule;
import de.example.reader.process.ScraperConfig;

import java.util.List;

/**
 * Einstellungen eines Abos (Abschnitt 10.6). {@code title}, {@code feedUrl} und {@code sourceType} sind nur
 * zum Lesen; {@code scraper} gilt nur für Web-Feeds.
 */
public record FeedSettings(
        String title,
        String customTitle,
        Long folderId,
        Integer fetchIntervalMinutes,
        boolean paused,
        String userAgent,
        boolean fullText,
        String contentSelector,
        List<String> removeSelectors,
        List<RewriteRule> rewriteRules,
        SourceType sourceType,
        String feedUrl,
        ScraperConfig scraper) {

    public FeedSettings {
        removeSelectors = removeSelectors == null ? List.of() : removeSelectors;
        rewriteRules = rewriteRules == null ? List.of() : rewriteRules;
    }
}
