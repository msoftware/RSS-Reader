package de.example.reader.service;

import de.example.reader.ai.AiConditionService;
import de.example.reader.domain.Feed;
import de.example.reader.domain.SourceType;
import de.example.reader.fetch.FetchException;
import de.example.reader.fetch.FetchProperties;
import de.example.reader.fetch.FetchResponse;
import de.example.reader.fetch.FeedParser;
import de.example.reader.fetch.HttpFetcher;
import de.example.reader.fetch.ParsedEntry;
import de.example.reader.fetch.ParsedFeed;
import de.example.reader.process.FeedProcessing;
import de.example.reader.process.FeedSettingsCodec;
import de.example.reader.process.FullTextLoader;
import de.example.reader.process.ScraperConfig;
import de.example.reader.process.WebFeedParser;
import de.example.reader.repository.FeedRepository;
import de.example.reader.rules.CompiledRule;
import de.example.reader.rules.RuleRunner;
import de.example.reader.rules.RuleSubject;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
    /** Höchstzahl der Volltexte je Abruf; die übrigen neuen Artikel behalten den Feed-Inhalt. */
    static final int MAX_FULL_TEXTS = 30;
    /** Höchstzahl der Artikel je Abruf, die dem Modell für KI-Bedingungen vorgelegt werden (FA-E.2.8). */
    static final int MAX_AI_ARTICLES = 100;

    private final FeedRepository feeds;
    private final HttpFetcher fetcher;
    private final FeedParser parser;
    private final ArticleIngestService ingest;
    private final SettingsService settings;
    private final WebFeedParser webParser;
    private final FullTextLoader fullTextLoader;
    private final FeedSettingsCodec codec;
    private final RuleRunner ruleRunner;
    private final AiConditionService aiConditions;
    private final Clock clock;
    private final ExecutorService executor;
    private final Set<Long> inFlight = ConcurrentHashMap.newKeySet();

    public FeedRefreshService(FeedRepository feeds, HttpFetcher fetcher, FeedParser parser, ArticleIngestService ingest,
                              SettingsService settings, WebFeedParser webParser, FullTextLoader fullTextLoader,
                              FeedSettingsCodec codec, RuleRunner ruleRunner, AiConditionService aiConditions,
                              Clock clock, FetchProperties properties) {
        this.feeds = feeds;
        this.fetcher = fetcher;
        this.parser = parser;
        this.ingest = ingest;
        this.settings = settings;
        this.webParser = webParser;
        this.fullTextLoader = fullTextLoader;
        this.codec = codec;
        this.ruleRunner = ruleRunner;
        this.aiConditions = aiConditions;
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

    /** Ruft alle Abos ab, die nicht pausiert sind. */
    public void refreshAllAsync() {
        refreshAsync(feeds.findAll().stream().filter(f -> !f.isPaused()).map(Feed::getId).toList());
    }

    /**
     * Ruft alle fälligen Abos ab: Intervall des Abos oder aus den Einstellungen (FA-E.6.5), verdoppelt je
     * Fehler, höchstens 24 h. Pausierte Abos werden übersprungen.
     */
    public int refreshDueFeeds() {
        Instant now = clock.instant();
        Duration global = Duration.ofMinutes(settings.get().refreshIntervalMinutes());
        List<Long> due = feeds.findAll().stream()
                .filter(f -> !f.isPaused())
                .filter(f -> isDue(f, f.getFetchIntervalMinutes() != null
                        ? Duration.ofMinutes(f.getFetchIntervalMinutes()) : global, now))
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
            FeedProcessing processing = codec.processing(feed);
            FetchResponse response = fetcher.fetch(feed.getFeedUrl(), feed.getEtag(), feed.getLastModified(),
                    processing.userAgent());
            if (response.notModified()) {
                ingest.markNotModified(feedId, response, now);
                logFetch(feedId, name, "304", 0, start);
                return new RefreshOutcome(feedId, "NOT_MODIFIED", 0, null);
            }
            ParsedFeed parsed = parse(feed, response, now);
            Map<String, String> fullTexts = Map.of();
            if (processing.fullText()) {
                fullTexts = loadFullTexts(feedId, parsed, processing);
            }
            Map<String, Map<String, Boolean>> aiVerdicts = aiVerdicts(feedId, parsed, now, fullTexts);
            int created = ingest.applyFetch(feedId, response, parsed, now, fullTexts, aiVerdicts);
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

    private ParsedFeed parse(Feed feed, FetchResponse response, Instant now) throws FetchException {
        if (feed.getSourceType() != SourceType.WEB) {
            return parser.parse(response.body(), response.contentType(), response.finalUrl(), now);
        }
        ScraperConfig config = codec.scraperConfig(feed);
        try {
            return webParser.parse(response, config, now, ZoneId.systemDefault()).feed();
        } catch (IllegalArgumentException e) {
            throw new FetchException(e.getMessage());
        }
    }

    /** Lädt die Volltexte der neuen Einträge, höchstens {@link #MAX_FULL_TEXTS} (FA-K.1). */
    private Map<String, String> loadFullTexts(Long feedId, ParsedFeed parsed, FeedProcessing processing) {
        Set<String> unknown = ingest.unknownGuids(feedId, parsed.entries());
        Map<String, String> links = new LinkedHashMap<>();
        for (ParsedEntry entry : parsed.entries()) {
            if (links.size() >= MAX_FULL_TEXTS) {
                break;
            }
            if (unknown.contains(entry.guid()) && entry.link() != null) {
                links.putIfAbsent(entry.guid(), entry.link());
            }
        }
        return links.isEmpty() ? Map.of() : fullTextLoader.loadAll(links, processing);
    }

    /**
     * Antworten auf KI-Bedingungen für die neuen Artikel, eingeholt vor der Schreib-Transaktion, damit ein
     * langsamer Anbieter keine Datenbankverbindung blockiert (FA-E.2.8).
     */
    private Map<String, Map<String, Boolean>> aiVerdicts(Long feedId, ParsedFeed parsed, Instant now,
                                                         Map<String, String> fullTexts) {
        List<CompiledRule> rules = ruleRunner.activeRules();
        if (!AiConditionService.anyAi(rules) || aiConditions.unavailableReason() != null) {
            return Map.of();
        }
        Map<String, RuleSubject> subjects = ingest.previewNew(feedId, parsed, now, fullTexts);
        aiConditions.resolve(rules, List.copyOf(subjects.values()), now, MAX_AI_ARTICLES);
        Map<String, Map<String, Boolean>> result = new LinkedHashMap<>();
        subjects.forEach((guid, subject) -> {
            if (!subject.aiVerdicts().isEmpty()) {
                result.put(guid, subject.aiVerdicts());
            }
        });
        return result;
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
