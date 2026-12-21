package de.example.reader.service;

import de.example.reader.domain.Feed;
import de.example.reader.fetch.FetchException;
import de.example.reader.fetch.FetchResponse;
import de.example.reader.fetch.HttpFetcher;
import de.example.reader.fetch.TextUtils;
import de.example.reader.fetch.UrlUtils;
import de.example.reader.process.FeedSettingsCodec;
import de.example.reader.process.ScraperConfig;
import de.example.reader.process.WebFeedParser;
import de.example.reader.repository.FeedFolderRepository;
import de.example.reader.repository.FeedRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

/** Web-Feeds für Seiten ohne RSS: Vorschau und Abonnieren (Abschnitt 10.5). */
@Service
public class WebFeedService {

    /** So viele Einträge zeigt die Vorschau (FA-E.5.2). */
    public static final int PREVIEW_ITEMS = 10;

    /** Vorschau: Seitentitel, erste Einträge und Zahlen über alle Einträge. */
    public record Preview(String pageTitle, String pageUrl, int total, int valid,
                          List<WebFeedParser.PreviewItem> items) {
    }

    private final FeedRepository feeds;
    private final FeedFolderRepository folders;
    private final HttpFetcher fetcher;
    private final WebFeedParser parser;
    private final FeedSettingsCodec codec;
    private final ArticleIngestService ingest;
    private final Clock clock;

    public WebFeedService(FeedRepository feeds, FeedFolderRepository folders, HttpFetcher fetcher,
                          WebFeedParser parser, FeedSettingsCodec codec, ArticleIngestService ingest, Clock clock) {
        this.feeds = feeds;
        this.folders = folders;
        this.fetcher = fetcher;
        this.parser = parser;
        this.codec = codec;
        this.ingest = ingest;
        this.clock = clock;
    }

    public Preview preview(String url, ScraperConfig config) {
        Loaded loaded = load(url, config);
        List<WebFeedParser.PreviewItem> items = loaded.result().items();
        int valid = (int) items.stream().filter(i -> i.missing().isEmpty()).count();
        return new Preview(loaded.result().feed().title(), loaded.response().finalUrl(), items.size(), valid,
                items.subList(0, Math.min(PREVIEW_ITEMS, items.size())));
    }

    public Feed subscribe(String url, Long folderId, ScraperConfig config) {
        if (folderId != null && !folders.existsById(folderId)) {
            throw ApiException.notFound("Feed-Ordner nicht gefunden.");
        }
        Loaded loaded = load(url, config);
        if (loaded.result().feed().entries().isEmpty()) {
            throw ApiException.unprocessable("Mit diesen Selektoren wurde auf der Seite kein vollständiger Eintrag "
                    + "gefunden. Bitte die Vorschau prüfen.");
        }
        return ingest.createFeed(loaded.url(), folderId, codec.writeScraperConfig(loaded.config()),
                loaded.response(), loaded.result().feed(), clock.instant());
    }

    private record Loaded(String url, ScraperConfig config, FetchResponse response, WebFeedParser.Result result) {
    }

    private Loaded load(String url, ScraperConfig config) {
        String normalized;
        ScraperConfig clean;
        try {
            normalized = UrlUtils.normalizeUserUrl(url);
            WebFeedParser.validate(config);
            clean = normalize(config);
        } catch (FetchException | IllegalArgumentException e) {
            throw ApiException.badRequest(e.getMessage());
        }
        if (feeds.existsByFeedUrl(normalized)) {
            throw new ApiException(HttpStatus.CONFLICT, "/problems/duplicate-feed", FeedService.DUPLICATE_MESSAGE,
                    Map.of());
        }
        FetchResponse response;
        try {
            response = fetcher.fetch(normalized);
        } catch (FetchException e) {
            throw ApiException.unprocessable("Die Seite konnte nicht geladen werden: " + e.getMessage());
        }
        Instant now = clock.instant();
        return new Loaded(normalized, clean, response, parser.parse(response, clean, now, ZoneId.systemDefault()));
    }

    /** Entfernt Leerraum und leere Felder. */
    static ScraperConfig normalize(ScraperConfig c) {
        return new ScraperConfig(strip(c.itemSelector()), strip(c.titleSelector()), strip(c.linkSelector()),
                strip(c.dateSelector()), strip(c.dateFormat()), strip(c.summarySelector()), strip(c.imageSelector()));
    }

    private static String strip(String value) {
        String v = TextUtils.blankToNull(value);
        return v == null ? null : v.strip();
    }
}
