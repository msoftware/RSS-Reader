package de.example.reader.service;

import de.example.reader.domain.Article;
import de.example.reader.domain.Feed;
import de.example.reader.domain.FeedFolder;
import de.example.reader.fetch.FetchResponse;
import de.example.reader.fetch.ParsedEntry;
import de.example.reader.fetch.ParsedFeed;
import de.example.reader.fetch.TextUtils;
import de.example.reader.repository.ArticleRepository;
import de.example.reader.rules.RuleOutcome;
import de.example.reader.rules.RuleRunner;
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
import java.util.List;
import java.util.Map;
import java.util.Objects;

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

    public ArticleIngestService(FeedRepository feeds, FeedFolderRepository folders, ArticleRepository articles,
                                IndexSyncService indexSync, SettingsService settings, RuleRunner ruleRunner) {
        this.feeds = feeds;
        this.folders = folders;
        this.articles = articles;
        this.indexSync = indexSync;
        this.settings = settings;
        this.ruleRunner = ruleRunner;
    }

    /** Legt ein neues Abo an und speichert die bereits abgerufenen Artikel (FA-1.3). */
    @Transactional
    public Feed createFeed(String feedUrl, Long folderId, FetchResponse response, ParsedFeed parsed, Instant now) {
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
        feeds.save(feed);
        // Keine Benachrichtigungen für die Artikel, die beim Abonnieren schon im Feed stehen
        applyParsed(feed, response, parsed, now, null, false);
        return feed;
    }

    /** Übernimmt einen erfolgreichen Abruf. Liefert die Anzahl neuer Artikel. */
    @Transactional
    public int applyFetch(Long feedId, FetchResponse response, ParsedFeed parsed, Instant now) {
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
        // Einträge, die älter als die Aufbewahrungsdauer sind und fehlen, hat die Aufbewahrung gelöscht.
        // Sie werden nicht erneut als ungelesen angelegt. Beim ersten Abruf eines Abos gilt das nicht.
        Instant skipBefore = feed.getLastSuccessAt() == null
                ? null
                : now.minus(Duration.ofDays(settings.get().retentionDays()));
        int created = applyParsed(feed, response, parsed, now, skipBefore, true);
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
            feed.setErrorCount(feed.getErrorCount() + 1);
            feed.setLastError(TextUtils.limit(error, 2000));
        });
    }

    private int applyParsed(Feed feed, FetchResponse response, ParsedFeed parsed, Instant now, Instant skipBefore,
                            boolean notify) {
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
                copyContent(article, entry);
                toSave.add(article);
            } else if (!Objects.equals(article.getTitle(), entry.title())
                    || !Objects.equals(article.getContent(), entry.content())) {
                // Nur Titel und Inhalt zählen; Lesestatus, Stern und Speicherordner bleiben
                copyContent(article, entry);
            }
        }
        // FA-E.2.4: Duplikaterkennung → Regeln → Speichern und Indizieren
        Map<Article, RuleOutcome> outcomes = ruleRunner.beforeSave(toSave, now);
        articles.saveAll(toSave);
        ruleRunner.afterSave(outcomes, now, notify);
        return toSave.size();
    }

    private static void copyContent(Article article, ParsedEntry entry) {
        article.setTitle(entry.title());
        article.setLink(entry.link());
        article.setAuthor(entry.author());
        article.setContent(entry.content());
        article.setSummary(entry.summary());
        article.setImageUrl(entry.imageUrl());
        article.setCategoryList(entry.categories());
    }

    private static void markSuccess(Feed feed, Instant now) {
        feed.setLastFetchedAt(now);
        feed.setLastSuccessAt(now);
        feed.setErrorCount(0);
        feed.setLastError(null);
    }
}
