package de.example.reader.service;

import de.example.reader.domain.Article;
import de.example.reader.domain.ArticleOrigin;
import de.example.reader.fetch.FeedCandidate;
import de.example.reader.fetch.FeedDiscovery;
import de.example.reader.fetch.FetchException;
import de.example.reader.fetch.FetchResponse;
import de.example.reader.fetch.HttpFetcher;
import de.example.reader.fetch.TextUtils;
import de.example.reader.fetch.UrlUtils;
import de.example.reader.process.PageExtractor;
import de.example.reader.repository.ArticleRepository;
import de.example.reader.repository.SaveFolderRepository;
import de.example.reader.search.IndexSyncService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Beliebige Webseiten speichern (Abschnitt 10.4): Die Seite wird geladen, ihr Haupttext
 * herausgezogen und als Artikel ohne Abo abgelegt. Gespeicherte Seiten fallen nie unter die
 * Aufbewahrungsregel.
 */
@Service
public class PageService {

    /**
     * Ergebnis von „Seite speichern“.
     *
     * @param existing die Seite war schon gespeichert; nur die Speicherordner kamen dazu
     * @param error    Meldung, falls die Seite sich nicht laden ließ (sie ist trotzdem gespeichert)
     * @param feeds    Feeds, die die Seite anbietet (FA-E.4.5)
     */
    public record SaveResult(ArticleDetail page, boolean existing, String error, List<FeedCandidate> feeds) {
    }

    private record Loaded(FetchResponse response, PageExtractor.Page page, String error, List<FeedCandidate> feeds) {
    }

    private final HttpFetcher fetcher;
    private final FeedDiscovery discovery;
    private final PageExtractor extractor;
    private final ArticleRepository articles;
    private final SaveFolderRepository saveFolders;
    private final ArticleService articleService;
    private final IndexSyncService indexSync;
    private final TransactionTemplate tx;
    private final Clock clock;

    public PageService(HttpFetcher fetcher, FeedDiscovery discovery, PageExtractor extractor,
                       ArticleRepository articles, SaveFolderRepository saveFolders, ArticleService articleService,
                       IndexSyncService indexSync, TransactionTemplate tx, Clock clock) {
        this.fetcher = fetcher;
        this.discovery = discovery;
        this.extractor = extractor;
        this.articles = articles;
        this.saveFolders = saveFolders;
        this.articleService = articleService;
        this.indexSync = indexSync;
        this.tx = tx;
        this.clock = clock;
    }

    /**
     * Speichert eine Seite (FA-E.4.2 bis FA-E.4.4).
     *
     * @param title         Titel, falls die Seite sich nicht laden lässt oder keinen eigenen hat
     * @param saveFolderIds Speicherordner, in die die Seite kommt (darf leer sein)
     */
    public SaveResult save(String url, String title, Collection<Long> saveFolderIds) {
        String normalized;
        try {
            normalized = UrlUtils.normalizeUserUrl(url);
        } catch (FetchException e) {
            throw ApiException.badRequest(e.getMessage());
        }
        Set<Long> folderIds = new LinkedHashSet<>(saveFolderIds == null ? List.of() : saveFolderIds);
        if (saveFolders.findAllById(folderIds).size() != folderIds.size()) {
            throw ApiException.notFound("Mindestens ein Speicherordner wurde nicht gefunden.");
        }
        String fallbackTitle = TextUtils.limit(TextUtils.blankToNull(title), 1000);
        String hash = TextUtils.sha256(normalized);

        Long existingId = tx.execute(status -> articles.findPagesByGuidHash(hash).stream()
                .findFirst().map(Article::getId).orElse(null));
        if (existingId != null) {
            Set<Long> wanted = new LinkedHashSet<>(articleService.get(existingId).saveFolderIds());
            wanted.addAll(folderIds);
            articleService.setSaveFolders(existingId, wanted);
            return new SaveResult(articleService.get(existingId), true, null, List.of());
        }

        // Laden außerhalb der Transaktion: der Abruf kann Sekunden dauern
        Loaded loaded = load(normalized);
        Instant now = clock.instant();
        Long id = tx.execute(status -> {
            Instant published = loaded.page() != null && loaded.page().publishedAt() != null
                    ? loaded.page().publishedAt() : now;
            Article article = new Article(null, normalized, hash, published, now);
            article.setOrigin(ArticleOrigin.PAGE);
            article.setLink(loaded.response() != null ? loaded.response().finalUrl() : normalized);
            article.setFeedTitleSnapshot(domain(article.getLink()));
            if (loaded.page() != null) {
                apply(article, loaded.page(), fallbackTitle);
            } else {
                article.setTitle(fallbackTitle != null ? fallbackTitle : TextUtils.limit(normalized, 1000));
                article.setFetchFailed(true);
            }
            return articles.save(article).getId();
        });
        if (!folderIds.isEmpty()) {
            articleService.setSaveFolders(id, folderIds);
        }
        return new SaveResult(articleService.get(id), false, loaded.error(), loaded.feeds());
    }

    /** „Erneut laden“ (FA-E.4.4): Lesestatus, Stern und Speicherordner bleiben erhalten. */
    public ArticleDetail refetch(Long id) {
        String url = tx.execute(status -> requirePage(id).getLink());
        Loaded loaded = load(url);
        if (loaded.page() == null) {
            throw ApiException.unprocessable("Die Seite ließ sich nicht laden: " + loaded.error());
        }
        tx.executeWithoutResult(status -> {
            Article article = requirePage(id);
            article.setLink(loaded.response().finalUrl());
            if (loaded.page().publishedAt() != null) {
                article.setPublishedAt(loaded.page().publishedAt());
            }
            apply(article, loaded.page(), article.getTitle());
        });
        return articleService.get(id);
    }

    /** Löscht eine gespeicherte Seite endgültig, auch aus allen Speicherordnern. */
    public void delete(Long id) {
        tx.executeWithoutResult(status -> {
            requirePage(id);
            articles.deleteByIds(List.of(id));
            indexSync.purge(List.of(id));
        });
    }

    private Article requirePage(Long id) {
        return articles.findById(id).filter(Article::isPage)
                .orElseThrow(() -> ApiException.notFound("Gespeicherte Seite nicht gefunden."));
    }

    private Loaded load(String url) {
        FetchResponse response;
        try {
            response = fetcher.fetch(url);
        } catch (FetchException e) {
            return new Loaded(null, null, e.getMessage(), List.of());
        }
        if (!discovery.looksLikeHtml(response)) {
            return new Loaded(response, null, "Unter der Adresse liegt keine HTML-Seite.", List.of());
        }
        try {
            return new Loaded(response, extractor.extract(response, ZoneId.systemDefault()), null,
                    discovery.discover(response));
        } catch (RuntimeException e) {
            return new Loaded(response, null, "Die Seite ließ sich nicht auslesen.", List.of());
        }
    }

    private static void apply(Article article, PageExtractor.Page page, String fallbackTitle) {
        String title = page.title() != null ? page.title() : fallbackTitle;
        article.setTitle(title != null ? title : TextUtils.limit(article.getLink(), 1000));
        article.setAuthor(page.author());
        article.setImageUrl(page.imageUrl());
        article.setContent(page.content());
        article.setSummary(page.summary());
        article.setReadingTimeMinutes(page.readingTimeMinutes());
        article.setFetchFailed(false);
    }

    /** Domain als Quellenname, ohne {@code www.} (FA-E.4.3). */
    static String domain(String url) {
        try {
            String host = URI.create(url).getHost();
            if (host == null) {
                return null;
            }
            host = host.toLowerCase(Locale.ROOT);
            return host.startsWith("www.") ? host.substring(4) : host;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
