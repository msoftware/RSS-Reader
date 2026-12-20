package de.example.reader.service;

import de.example.reader.domain.Feed;
import de.example.reader.fetch.FetchException;
import de.example.reader.fetch.FetchProperties;
import de.example.reader.fetch.FetchResponse;
import de.example.reader.fetch.FeedParser;
import de.example.reader.fetch.HttpFetcher;
import de.example.reader.fetch.ParsedFeed;
import de.example.reader.repository.FeedRepository;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Ruft Abos ab (FA-2.1 bis FA-2.4, FA-2.8). Höchstens {@code reader.fetch.parallelism} Abrufe laufen
 * parallel; ein Fehler betrifft nur das eine Abo.
 */
@Service
public class FeedRefreshService {

    private static final Logger log = LoggerFactory.getLogger(FeedRefreshService.class);
    private static final Duration MAX_INTERVAL = Duration.ofHours(24);

    private final FeedRepository feeds;
    private final HttpFetcher fetcher;
    private final FeedParser parser;
    private final ArticleIngestService ingest;
    private final SettingsService settings;
    private final Clock clock;
    private final ExecutorService executor;
    private final Set<Long> inFlight = ConcurrentHashMap.newKeySet();

    public FeedRefreshService(FeedRepository feeds, HttpFetcher fetcher, FeedParser parser, ArticleIngestService ingest,
                              SettingsService settings, Clock clock, FetchProperties properties) {
        this.feeds = feeds;
        this.fetcher = fetcher;
        this.parser = parser;
        this.ingest = ingest;
        this.settings = settings;
        this.clock = clock;
        AtomicInteger counter = new AtomicInteger();
        this.executor = Executors.newFixedThreadPool(properties.parallelism(), r -> {
            Thread t = new Thread(r, "feed-fetch-" + counter.incrementAndGet());
            t.setDaemon(true);
            return t;
        });
    }

    /** Ruft ein Abo sofort ab und wartet auf das Ergebnis. */
    public RefreshOutcome refresh(Long feedId) {
        if (!feeds.existsById(feedId)) {
            throw ApiException.notFound("Abo nicht gefunden.");
        }
        if (!inFlight.add(feedId)) {
            return new RefreshOutcome(feedId, "SKIPPED", 0, null);
        }
        try {
            return doRefresh(feedId);
        } finally {
            inFlight.remove(feedId);
        }
    }

    /** Ruft die Abos im Hintergrund ab. */
    public void refreshAsync(Collection<Long> feedIds) {
        for (Long id : feedIds) {
            if (inFlight.add(id)) {
                executor.submit(() -> {
                    try {
                        doRefresh(id);
                    } catch (RuntimeException e) {
                        log.warn("Abruf von Abo {} fehlgeschlagen", id, e);
                    } finally {
                        inFlight.remove(id);
                    }
                });
            }
        }
    }

    public void refreshAllAsync() {
        refreshAsync(feeds.findAll().stream().map(Feed::getId).toList());
    }

    /** Ruft alle fälligen Abos ab: Intervall aus den Einstellungen, verdoppelt je Fehler, höchstens 24 h. */
    public int refreshDueFeeds() {
        Instant now = clock.instant();
        Duration interval = Duration.ofMinutes(settings.get().refreshIntervalMinutes());
        List<Long> due = feeds.findAll().stream()
                .filter(f -> isDue(f, interval, now))
                .map(Feed::getId)
                .toList();
        refreshAsync(due);
        return due.size();
    }

    static boolean isDue(Feed feed, Duration baseInterval, Instant now) {
        if (feed.getLastFetchedAt() == null) {
            return true;
        }
        return !now.isBefore(feed.getLastFetchedAt().plus(effectiveInterval(baseInterval, feed.getErrorCount())));
    }

    static Duration effectiveInterval(Duration base, int errorCount) {
        Duration result = base;
        for (int i = 0; i < errorCount && result.compareTo(MAX_INTERVAL) < 0; i++) {
            result = result.multipliedBy(2);
        }
        return result.compareTo(MAX_INTERVAL) > 0 ? MAX_INTERVAL : result;
    }

    private RefreshOutcome doRefresh(Long feedId) {
        Feed feed = feeds.findById(feedId).orElse(null);
        if (feed == null) {
            return new RefreshOutcome(feedId, "SKIPPED", 0, null);
        }
        long start = System.nanoTime();
        Instant now = clock.instant();
        String name = feed.getDisplayTitle();
        try {
            FetchResponse response = fetcher.fetch(feed.getFeedUrl(), feed.getEtag(), feed.getLastModified(), null);
            if (response.notModified()) {
                ingest.markNotModified(feedId, response, now);
                logFetch(feedId, name, "304", 0, start);
                return new RefreshOutcome(feedId, "NOT_MODIFIED", 0, null);
            }
            ParsedFeed parsed = parser.parse(response.body(), response.contentType(), response.finalUrl(), now);
            int created = ingest.applyFetch(feedId, response, parsed, now);
            logFetch(feedId, name, "OK", created, start);
            return new RefreshOutcome(feedId, "OK", created, null);
        } catch (FetchException e) {
            ingest.markError(feedId, e.getMessage(), now);
            logFetch(feedId, name, "Fehler: " + e.getMessage(), 0, start);
            return new RefreshOutcome(feedId, "ERROR", 0, e.getMessage());
        } catch (RuntimeException e) {
            ingest.markError(feedId, "Interner Fehler beim Verarbeiten des Feeds", now);
            log.warn("Abo {} ({}) konnte nicht verarbeitet werden", feedId, name, e);
            return new RefreshOutcome(feedId, "ERROR", 0, "Interner Fehler beim Verarbeiten des Feeds");
        }
    }

    private static void logFetch(Long feedId, String name, String status, int created, long start) {
        log.info("Abruf Abo {} \"{}\": Status {}, {} neue Artikel, {} ms",
                feedId, name, status, created, Duration.ofNanos(System.nanoTime() - start).toMillis());
    }

    @PreDestroy
    void shutdown() {
        executor.shutdownNow();
    }
}
