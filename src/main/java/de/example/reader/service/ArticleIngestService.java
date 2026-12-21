package de.example.reader.service;

import de.example.reader.domain.Article;
import de.example.reader.domain.Feed;
import de.example.reader.domain.FeedFolder;
import de.example.reader.domain.SourceType;
import de.example.reader.fetch.FetchResponse;
import de.example.reader.fetch.ParsedEntry;
import de.example.reader.fetch.ParsedFeed;
import de.example.reader.fetch.TextUtils;
import de.example.reader.process.ContentProcessor;
import de.example.reader.process.FeedProcessing;
import de.example.reader.process.FeedSettingsCodec;
import de.example.reader.repository.ArticleRepository;
import de.example.reader.rules.RuleOutcome;
import de.example.reader.rules.RuleRunner;
import de.example.reader.rules.RuleSubject;
import de.example.reader.repository.FeedFolderRepository;
import de.example.reader.repository.FeedRepository;
import de.example.reader.search.IndexSyncService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Speichert das Ergebnis eines Feed-Abrufs in einer Transaktion je Abo: Metadaten des Abos,
 * neue Artikel und geänderte Artikel (Erkennung von Duplikaten, Abschnitt 3).
 */
@Service
public class ArticleIngestService {

    private static final int CHUNK = 500;

    private final FeedRepository feeds;
    private final FeedFolderRepository folders;
    private final ArticleRepository articles;
    private final IndexSyncService indexSync;
    private final SettingsService settings;
    private final RuleRunner ruleRunner;
    private final ContentProcessor processor;
    private final FeedSettingsCodec codec;
    private final FeedStatsService stats;

    public ArticleIngestService(FeedRepository feeds, FeedFolderRepository folders, ArticleRepository articles,
                                IndexSyncService indexSync, SettingsService settings, RuleRunner ruleRunner,
                                ContentProcessor processor, FeedSettingsCodec codec, FeedStatsService stats) {
        this.feeds = feeds;
        this.folders = folders;
        this.articles = articles;
        this.indexSync = indexSync;
        this.settings = settings;
        this.ruleRunner = ruleRunner;
        this.processor = processor;
        this.codec = codec;
        this.stats = stats;
    }

    /** Legt ein neues Abo an und speichert die bereits abgerufenen Artikel (FA-1.3). */
    @Transactional
    public Feed createFeed(String feedUrl, Long folderId, FetchResponse response, ParsedFeed parsed, Instant now) {
        return createFeed(feedUrl, folderId, null, response, parsed, now);
    }

    /**
     * Legt ein Abo an; mit {@code scraperConfig} als Web-Feed für eine Seite ohne RSS (Abschnitt 10.5).
     */
    @Transactional
    public Feed createFeed(String feedUrl, Long folderId, String scraperConfig, FetchResponse response,
                           ParsedFeed parsed, Instant now) {
        if (feeds.existsByFeedUrl(feedUrl)) {
            throw ApiException.conflict(FeedService.DUPLICATE_MESSAGE);
        }
        Feed feed = new Feed(feedUrl, now);
        if (folderId != null) {
            FeedFolder folder = folders.findById(folderId)
                    .orElseThrow(() -> ApiException.notFound("Feed-Ordner nicht gefunden."));
            feed.setFolder(folder);
        }
        feed.setPosition(feeds.maxPosition() + 1);
        if (scraperConfig != null) {
            feed.setSourceType(SourceType.WEB);
            feed.setScraperConfig(scraperConfig);
        }
        feeds.save(feed);
        // Keine Benachrichtigungen für die Artikel, die beim Abonnieren schon im Feed stehen
        applyParsed(feed, response, parsed, now, null, false, Map.of(), Map.of());
        return feed;
    }

    /** GUIDs der Einträge, die noch nicht gespeichert sind (für „Volltext laden“ vor dem Speichern). */
    @Transactional(readOnly = true)
    public Set<String> unknownGuids(Long feedId, List<ParsedEntry> entries) {
        Map<String, String> byHash = new LinkedHashMap<>();
        for (ParsedEntry entry : entries) {
            byHash.putIfAbsent(TextUtils.sha256(entry.guid()), entry.guid());
        }
        List<String> hashes = new ArrayList<>(byHash.keySet());
        for (int i = 0; i < hashes.size(); i += CHUNK) {
            articles.findExistingGuidHashes(feedId, hashes.subList(i, Math.min(hashes.size(), i + CHUNK)))
                    .forEach(byHash::remove);
        }
        return new LinkedHashSet<>(byHash.values());
    }

    /** Übernimmt einen erfolgreichen Abruf. Liefert die Anzahl neuer Artikel. */
    @Transactional
    public int applyFetch(Long feedId, FetchResponse response, ParsedFeed parsed, Instant now) {
        return applyFetch(feedId, response, parsed, now, Map.of());
    }

    /**
     * Übernimmt einen erfolgreichen Abruf.
     *
     * @param fullTexts bereits geladene Volltexte je GUID (FA-K.1)
     * @return Anzahl neuer Artikel
     */
    @Transactional
    public int applyFetch(Long feedId, FetchResponse response, ParsedFeed parsed, Instant now,
                          Map<String, String> fullTexts) {
        return applyFetch(feedId, response, parsed, now, fullTexts, Map.of());
    }

    /**
     * Übernimmt einen erfolgreichen Abruf.
     *
     * @param fullTexts  bereits geladene Volltexte je GUID (FA-K.1)
     * @param aiVerdicts vorab eingeholte Antworten auf KI-Bedingungen je GUID (FA-E.2.8)
     * @return Anzahl neuer Artikel
     */
    @Transactional
    public int applyFetch(Long feedId, FetchResponse response, ParsedFeed parsed, Instant now,
                          Map<String, String> fullTexts, Map<String, Map<String, Boolean>> aiVerdicts) {
        Feed feed = feeds.findById(feedId).orElse(null);
        if (feed == null) {
            return 0; // inzwischen abbestellt
        }
        if (response.permanentUrl() != null && !response.permanentUrl().equals(feed.getFeedUrl())
                && !feeds.existsByFeedUrl(response.permanentUrl())) {
            // FA-2.3: Bei 301 wird feedUrl dauerhaft aktualisiert
            feed.setFeedUrl(response.permanentUrl());
        }
        String oldTitle = feed.getDisplayTitle();
        int created = applyParsed(feed, response, parsed, now, skipBefore(feed, now), true, fullTexts, aiVerdicts);
        if (!Objects.equals(oldTitle, feed.getDisplayTitle())) {
            articles.updateFeedTitleSnapshot(feed.getId(), feed.getDisplayTitle());
            indexSync.reindexAfterCommit(articles.findIdsByFeed(feed.getId()));
        }
        return created;
    }

    @Transactional
    public void markNotModified(Long feedId, FetchResponse response, Instant now) {
        feeds.findById(feedId).ifPresent(feed -> {
            if (response.permanentUrl() != null && !feeds.existsByFeedUrl(response.permanentUrl())) {
                feed.setFeedUrl(response.permanentUrl());
            }
            feed.setEtag(TextUtils.limit(response.etag(), 500));
            feed.setLastModified(TextUtils.limit(response.lastModified(), 100));
            markSuccess(feed, now);
        });
    }

    /** FA-2.4: Fehler zählen, Meldung merken. */
    @Transactional
    public void markError(Long feedId, String error, Instant now) {
        feeds.findById(feedId).ifPresent(feed -> {
            feed.setLastFetchedAt(now);
            if (feed.getErrorCount() == 0) {
                feed.setErrorSince(now);
            }
            feed.setErrorCount(feed.getErrorCount() + 1);
            feed.setLastError(TextUtils.limit(error, 2000));
        });
    }

    /**
     * Die Artikel, die ein Abruf neu anlegen würde, fertig verarbeitet, aber nicht gespeichert: für KI-Bedingungen,
     * die vor der Schreib-Transaktion geprüft werden (FA-E.2.8). Schlüssel ist die GUID.
     */
    @Transactional(readOnly = true)
    public Map<String, RuleSubject> previewNew(Long feedId, ParsedFeed parsed, Instant now, Map<String, String> fullTexts) {
        Feed feed = feeds.findById(feedId).orElse(null);
        if (feed == null) {
            return Map.of();
        }
        FeedProcessing processing = codec.processing(feed);
        Instant skipBefore = skipBefore(feed, now);
        Set<String> unknown = unknownGuids(feedId, parsed.entries());
        Map<String, RuleSubject> result = new LinkedHashMap<>();
        for (ParsedEntry entry : parsed.entries()) {
            if (!unknown.contains(entry.guid()) || result.containsKey(entry.guid())
                    || skipBefore != null && entry.publishedAt().isBefore(skipBefore)) {
                continue;
            }
            Article article = new Article(feed, entry.guid(), TextUtils.sha256(entry.guid()), entry.publishedAt(), now);
            String fullText = fullTexts.get(entry.guid());
            if (fullText != null) {
                article.setFullText(fullText);
            }
            copyContent(article, entry, processing);
            result.put(entry.guid(), RuleSubject.of(article));
        }
        return result;
    }

    /**
     * Einträge, die älter als die Aufbewahrungsdauer sind und fehlen, hat die Aufbewahrung gelöscht. Sie werden
     * nicht erneut als ungelesen angelegt. Beim ersten Abruf eines Abos gilt das nicht.
     */
    private Instant skipBefore(Feed feed, Instant now) {
        return feed.getLastSuccessAt() == null ? null : now.minus(Duration.ofDays(settings.get().retentionDays()));
    }

    private int applyParsed(Feed feed, FetchResponse response, ParsedFeed parsed, Instant now, Instant skipBefore,
                            boolean notify, Map<String, String> fullTexts, Map<String, Map<String, Boolean>> aiVerdicts) {
        FeedProcessing processing = codec.processing(feed);
        if (parsed.title() != null) {
            feed.setTitle(parsed.title());
        }
        if (parsed.siteUrl() != null) {
            feed.setSiteUrl(parsed.siteUrl());
        }
        if (parsed.description() != null) {
            feed.setDescription(parsed.description());
        }
        if (parsed.faviconUrl() != null) {
            feed.setFaviconUrl(parsed.faviconUrl());
        }
        feed.setEtag(TextUtils.limit(response.etag(), 500));
        feed.setLastModified(TextUtils.limit(response.lastModified(), 100));
        markSuccess(feed, now);

        // Doppelte Einträge innerhalb eines Feeds zusammenfassen
        Map<String, ParsedEntry> byHash = new LinkedHashMap<>();
        for (ParsedEntry entry : parsed.entries()) {
            byHash.putIfAbsent(TextUtils.sha256(entry.guid()), entry);
        }
        Map<String, Article> existing = new HashMap<>();
        List<String> hashes = new ArrayList<>(byHash.keySet());
        for (int i = 0; i < hashes.size(); i += CHUNK) {
            for (Article a : articles.findByFeedAndGuidHashes(feed.getId(), hashes.subList(i, Math.min(hashes.size(), i + CHUNK)))) {
                existing.put(a.getGuidHash(), a);
            }
        }

        List<Article> toSave = new ArrayList<>();
        // Rückwärts, damit der oberste Eintrag des Feeds bei gleichem Datum die höchste ID bekommt
        List<Map.Entry<String, ParsedEntry>> entries = new ArrayList<>(byHash.entrySet());
        for (int i = entries.size() - 1; i >= 0; i--) {
            String hash = entries.get(i).getKey();
            ParsedEntry entry = entries.get(i).getValue();
            Article article = existing.get(hash);
            if (article == null) {
                if (skipBefore != null && entry.publishedAt().isBefore(skipBefore)) {
                    continue;
                }
                article = new Article(feed, entry.guid(), hash, entry.publishedAt(), now);
                String fullText = fullTexts.get(entry.guid());
                if (fullText != null) {
                    article.setFullText(fullText);
                }
                copyContent(article, entry, processing);
                toSave.add(article);
            } else if (!Objects.equals(article.getSourceTitle(), entry.title())
                    || !Objects.equals(article.getSourceContent(), entry.content())) {
                // Nur Titel und Inhalt zählen; Lesestatus, Stern und Speicherordner bleiben
                copyContent(article, entry, processing);
            }
        }
        // FA-E.2.4: Duplikaterkennung → Regeln → Speichern und Indizieren
        Map<Article, RuleOutcome> outcomes = ruleRunner.beforeSave(toSave, now, aiVerdicts);
        articles.saveAll(toSave);
        // FA-E.8.3: Zähler überstehen die Aufbewahrungs-Löschung
        stats.recordNew(feed.getId(), toSave.stream().map(Article::getPublishedAt).toList());
        ruleRunner.afterSave(outcomes, now, notify);
        return toSave.size();
    }

    private void copyContent(Article article, ParsedEntry entry, FeedProcessing processing) {
        article.setLink(entry.link());
        article.setAuthor(entry.author());
        article.setImageUrl(entry.imageUrl());
        article.setCategoryList(entry.categories());
        article.setVideoDurationSeconds(entry.videoDurationSeconds());
        process(article, entry.title(), entry.content(), processing);
    }

    /**
     * Wendet die Einstellungen des Abos auf Titel und Inhalt aus dem Feed an (FA-E.6.2, FA-E.6.3)
     * und berechnet die Lesezeit (FA-E.7.1).
     */
    void process(Article article, String sourceTitle, String sourceContent, FeedProcessing processing) {
        ContentProcessor.Result result = processor.process(processing, sourceTitle, sourceContent,
                article.getFullText(), article.getImageUrl(), article.getLink());
        // Die Zusammenfassung entsteht wie im FeedParser aus dem Inhalt
        article.applyProcessed(sourceTitle, sourceContent, result.title(), result.content(), result.summary(),
                result.readingTimeMinutes());
    }

    private static void markSuccess(Feed feed, Instant now) {
        feed.setLastFetchedAt(now);
        feed.setLastSuccessAt(now);
        feed.setErrorCount(0);
        feed.setErrorSince(null);
        feed.setLastError(null);
    }
}
