package de.example.reader.process;

import de.example.reader.domain.Feed;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.util.Arrays;
import java.util.List;

/** Liest und schreibt die JSON-Spalten eines Abos ({@code rewriteRules}, {@code scraperConfig}). */
@Component
public class FeedSettingsCodec {

    private static final TypeReference<List<RewriteRule>> RULES = new TypeReference<>() {
    };

    private final JsonMapper json;

    public FeedSettingsCodec(JsonMapper json) {
        this.json = json;
    }

    public FeedProcessing processing(Feed feed) {
        return new FeedProcessing(feed.isFullText(), feed.getContentSelector(), removeSelectors(feed),
                rewriteRules(feed), feed.getUserAgent());
    }

    public List<String> removeSelectors(Feed feed) {
        return splitLines(feed.getRemoveSelectors());
    }

    public List<RewriteRule> rewriteRules(Feed feed) {
        if (feed.getRewriteRules() == null || feed.getRewriteRules().isBlank()) {
            return List.of();
        }
        try {
            return json.readValue(feed.getRewriteRules(), RULES);
        } catch (JacksonException e) {
            return List.of();
        }
    }

    public String writeRewriteRules(List<RewriteRule> rules) {
        return rules == null || rules.isEmpty() ? null : json.writeValueAsString(rules);
    }

    public ScraperConfig scraperConfig(Feed feed) {
        if (feed.getScraperConfig() == null || feed.getScraperConfig().isBlank()) {
            return null;
        }
        try {
            return json.readValue(feed.getScraperConfig(), ScraperConfig.class);
        } catch (JacksonException e) {
            return null;
        }
    }

    public String writeScraperConfig(ScraperConfig config) {
        return config == null ? null : json.writeValueAsString(config);
    }

    public static List<String> splitLines(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        return Arrays.stream(value.split("\n")).map(String::strip).filter(s -> !s.isEmpty()).toList();
    }
}
