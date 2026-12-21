package de.example.reader.service;

import de.example.reader.domain.Article;
import de.example.reader.domain.Feed;
import de.example.reader.domain.FeedFolder;
import de.example.reader.domain.RuleScope;
import de.example.reader.fetch.FeedCandidate;
import de.example.reader.fetch.FeedDiscovery;
import de.example.reader.fetch.FeedParser;
import de.example.reader.fetch.FetchException;
import de.example.reader.fetch.FetchResponse;
import de.example.reader.fetch.HttpFetcher;
import de.example.reader.fetch.ParsedFeed;
import de.example.reader.fetch.TextUtils;
import de.example.reader.fetch.UrlUtils;
import de.example.reader.repository.ArticleRepository;
import de.example.reader.repository.FeedFolderRepository;
import de.example.reader.repository.FeedRepository;
import de.example.reader.repository.RuleRepository;
import de.example.reader.search.IndexSyncService;
import de.example.reader.video.YouTubeLinks;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/** Abos anlegen, ändern und abbestellen (FA-1.1 bis FA-1.6). */
@Service
public class FeedService {

    public static final String DUPLICATE_MESSAGE = "Dieser Feed ist bereits abonniert";

    private final FeedRepository feeds;
    private final FeedFolderRepository folders;
    private final ArticleRepository articles;
    private final HttpFetcher fetcher;
    private final FeedParser parser;
    private final FeedDiscovery discovery;
    private final YouTubeLinks youtube;
    private final ArticleIngestService ingest;
    private final IndexSyncService indexSync;
    private final RuleRepository rules;
    private final Clock clock;

    public FeedService(FeedRepository feeds, FeedFolderRepository folders, ArticleRepository articles,
                       HttpFetcher fetcher, FeedParser parser, FeedDiscovery discovery, YouTubeLinks youtube,
                       ArticleIngestService ingest, IndexSyncService indexSync, RuleRepository rules, Clock clock) {
        this.feeds = feeds;
        this.folders = folders;
        this.articles = articles;
        this.fetcher = fetcher;
        this.parser = parser;
        this.discovery = discovery;
        this.youtube = youtube;
        this.ingest = ingest;
        this.indexSync = indexSync;
        this.rules = rules;
        this.clock = clock;
    }

    /**
     * Abonniert eine Feed- oder Website-URL. Bei einer HTML-Seite wird nach Feeds gesucht; bei
     * mehreren Treffern antwortet die Methode mit 409 und der Kandidatenliste.
     */
    public Feed subscribe(String url, Long folderId) {
        return subscribe(url, folderId, false);
    }

    /**
     * Wie oben; YouTube-Adressen (Kanal, Playlist, Video, {@code @name}) werden zum Feed des Kanals bzw. der
     * Playlist. Mit {@code excludeShorts} wird aus einem Kanal-Feed der Feed ohne Shorts.
     */
    public Feed subscribe(String url, Long folderId, boolean excludeShorts) {
        String normalized;
        try {
            normalized = UrlUtils.normalizeUserUrl(url);
        } catch (FetchException e) {
            throw ApiException.badRequest(e.getMessage());
        }
        if (folderId != null && !folders.existsById(folderId)) {
            throw ApiException.notFound("Feed-Ordner nicht gefunden.");
        }
        normalized = youTubeFeed(normalized);
        if (excludeShorts) {
            normalized = youtube.withoutShorts(normalized);
        }
        requireNotSubscribed(normalized);

        Instant now = clock.instant();
        FetchResponse response = load(normalized);
        String feedUrl = response.permanentUrl() != null ? response.permanentUrl() : normalized;

        if (discovery.looksLikeHtml(response)) {
            List<FeedCandidate> candidates = discovery.discover(response);
            if (candidates.isEmpty()) {
                throw ApiException.unprocessable("Unter dieser Adresse wurde kein RSS- oder Atom-Feed gefunden.");
            }
            if (candidates.size() > 1) {
                throw new ApiException(HttpStatus.CONFLICT, "/problems/feed-candidates",
                        "Auf dieser Seite gibt es mehrere Feeds. Bitte einen auswählen.",
                        Map.of("candidates", candidates));
            }
            feedUrl = candidates.getFirst().url();
            if (excludeShorts) {
                feedUrl = youtube.withoutShorts(feedUrl);
            }
            requireNotSubscribed(feedUrl);
            response = load(feedUrl);
            if (response.permanentUrl() != null) {
                feedUrl = response.permanentUrl();
            }
        }
        requireNotSubscribed(feedUrl);

        ParsedFeed parsed;
        try {
            parsed = parser.parse(response.body(), response.contentType(), response.finalUrl(), now);
        } catch (FetchException e) {
            throw ApiException.unprocessable(e.getMessage());
        }
        return ingest.createFeed(feedUrl, folderId, response, parsed, now);
    }

    /**
     * Feed-Adresse zu einer YouTube-Adresse: Kanal und Playlist direkt, ein Video über die Kanal-ID auf seiner
     * Seite. Andere Adressen (auch {@code /@name}, dessen Seite einen Feed-Link hat) bleiben unverändert.
     */
    private String youTubeFeed(String url) {
        if (!youtube.isYouTube(url)) {
            return url;
        }
        Optional<String> direct = youtube.directFeedUrl(url);
        if (direct.isPresent()) {
            return direct.get();
        }
        if (youtube.videoId(url).isEmpty()) {
            return url;
        }
        FetchResponse page = load(url);
        String html = new String(page.body(), StandardCharsets.UTF_8);
        return youtube.channelIdFromHtml(html).map(youtube::channelFeed)
                .orElseThrow(() -> ApiException.unprocessable("Zu diesem Video wurde kein YouTube-Kanal gefunden."));
    }

    private FetchResponse load(String url) {
        try {
            return fetcher.fetch(url);
        } catch (FetchException e) {
            throw ApiException.unprocessable("Die Adresse konnte nicht geladen werden: " + e.getMessage());
        }
    }

    private void requireNotSubscribed(String feedUrl) {
        if (feeds.existsByFeedUrl(feedUrl)) {
            throw new ApiException(HttpStatus.CONFLICT, "/problems/duplicate-feed", DUPLICATE_MESSAGE, Map.of());
        }
    }

    @Transactional(readOnly = true)
    public Feed get(Long id) {
        return feeds.findById(id).orElseThrow(() -> ApiException.notFound("Abo nicht gefunden."));
    }

    /** Ändert {@code customTitle} und/oder {@code folderId}; nur vorhandene Schlüssel zählen (PATCH). */
    @Transactional
    public Feed update(Long id, Map<String, Object> changes) {
        Feed feed = get(id);
        String oldTitle = feed.getDisplayTitle();
        if (changes.containsKey("customTitle")) {
            Object value = changes.get("customTitle");
            if (value != null && !(value instanceof String)) {
                throw ApiException.badRequest("customTitle muss Text sein.");
            }
            String title = TextUtils.blankToNull((String) value);
            if (title != null && title.length() > 500) {
                throw ApiException.badRequest("Der Name darf höchstens 500 Zeichen lang sein.");
            }
            feed.setCustomTitle(title);
        }
        if (changes.containsKey("folderId")) {
            Object value = changes.get("folderId");
            if (value == null) {
                feed.setFolder(null);
            } else if (value instanceof Number n) {
                FeedFolder folder = folders.findById(n.longValue())
                        .orElseThrow(() -> ApiException.notFound("Feed-Ordner nicht gefunden."));
                feed.setFolder(folder);
            } else {
                throw ApiException.badRequest("folderId muss eine Zahl oder null sein.");
            }
        }
        if (!Objects.equals(oldTitle, feed.getDisplayTitle())) {
            articles.updateFeedTitleSnapshot(feed.getId(), feed.getDisplayTitle());
            indexSync.reindexAfterCommit(articles.findIdsByFeed(feed.getId()));
        }
        return feed;
    }

    /**
     * Abo abbestellen (Abschnitt 3): Artikel ohne Stern und ohne Speicherordner werden gelöscht,
     * die übrigen bleiben mit {@code feed = null} und dem Feed-Namen im Schnappschuss erhalten.
     */
    @Transactional
    public void delete(Long id) {
        Feed feed = get(id);
        String title = feed.getDisplayTitle();
        List<Long> deletable = articles.findDeletableIdsOfFeed(id);
        for (int i = 0; i < deletable.size(); i += 1000) {
            articles.deleteByIds(deletable.subList(i, Math.min(deletable.size(), i + 1000)));
        }
        indexSync.purge(deletable);
        for (Article kept : articles.findKeptArticlesOfFeed(id)) {
            kept.setFeedTitleSnapshot(title);
            kept.setFeed(null);
        }
        articles.flush();
        // Regeln nur für dieses Abo entfallen
        rules.deleteByScope(RuleScope.FEED, id);
        feeds.delete(feed);
    }

    /** Neue Reihenfolge der Abos (FA-1.6), optional mit Wechsel des Feed-Ordners. */
    @Transactional
    public void reorder(List<Long> ids) {
        List<Feed> found = feeds.findAllById(ids);
        if (found.size() != new java.util.HashSet<>(ids).size()) {
            throw ApiException.notFound("Mindestens ein Abo wurde nicht gefunden.");
        }
        Map<Long, Feed> byId = new java.util.HashMap<>();
        found.forEach(f -> byId.put(f.getId(), f));
        int position = 0;
        for (Long id : ids) {
            byId.get(id).setPosition(position++);
        }
    }

    @Transactional(readOnly = true)
    public List<Long> allIds() {
        return new ArrayList<>(feeds.findAll().stream().map(Feed::getId).toList());
    }
}
