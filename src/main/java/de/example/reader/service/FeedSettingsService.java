package de.example.reader.service;

import com.google.re2j.Pattern;
import com.google.re2j.PatternSyntaxException;
import de.example.reader.domain.Article;
import de.example.reader.domain.Feed;
import de.example.reader.domain.SourceType;
import de.example.reader.fetch.TextUtils;
import de.example.reader.process.ContentProcessor;
import de.example.reader.process.FeedProcessing;
import de.example.reader.process.FeedSettingsCodec;
import de.example.reader.process.FullTextLoader;
import de.example.reader.process.ReadingTime;
import de.example.reader.process.RewriteRule;
import de.example.reader.process.ScraperConfig;
import de.example.reader.process.Selectors;
import de.example.reader.process.WebFeedParser;
import de.example.reader.repository.ArticleRepository;
import de.example.reader.repository.FeedRepository;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Einstellungen je Abo mit Vorschau und Neuverarbeitung (Abschnitt 10.6). */
@Service
public class FeedSettingsService {

    /** Erlaubte Abrufintervalle in Minuten (FA-E.6.1); {@code null} = Einstellung der App. */
    public static final Set<Integer> INTERVALS = Set.of(15, 30, 60, 180, 360, 1440);
    static final int MAX_SELECTORS = 20;
    static final int MAX_REWRITE_RULES = 20;
    static final int MAX_PATTERN = 500;
    /** Höchstzahl der Seiten, die „Auf vorhandene anwenden“ mit Volltext neu lädt. */
    static final int MAX_REPROCESS_FULL_TEXTS = 100;
    private static final int BATCH = 200;

    /** Titel, Inhalt und Lesezeit eines Artikels für die Vorschau. */
    public record Version(String title, String content, Integer readingTimeMinutes) {
    }

    /** Vorher und Nachher für den neuesten Artikel (FA-E.6.4). */
    public record Preview(Long articleId, String link, Version before, Version after, boolean fullTextRequested,
                          boolean fullTextLoaded) {
    }

    private final FeedRepository feeds;
    private final ArticleRepository articles;
    private final FeedService feedService;
    private final FeedSettingsCodec codec;
    private final ContentProcessor processor;
    private final FullTextLoader fullTextLoader;
    private final ArticleIngestService ingest;
    private final TransactionTemplate tx;

    public FeedSettingsService(FeedRepository feeds, ArticleRepository articles, FeedService feedService,
                               FeedSettingsCodec codec, ContentProcessor processor, FullTextLoader fullTextLoader,
                               ArticleIngestService ingest, TransactionTemplate tx) {
        this.feeds = feeds;
        this.articles = articles;
        this.feedService = feedService;
        this.codec = codec;
        this.processor = processor;
        this.fullTextLoader = fullTextLoader;
        this.ingest = ingest;
        this.tx = tx;
    }

    @Transactional(readOnly = true)
    public FeedSettings get(Long feedId) {
        Feed feed = feedService.get(feedId);
        return new FeedSettings(feed.getTitle(), feed.getCustomTitle(), feed.getFolderId(),
                feed.getFetchIntervalMinutes(), feed.isPaused(), feed.getUserAgent(), feed.isFullText(),
                feed.getContentSelector(), codec.removeSelectors(feed), codec.rewriteRules(feed), feed.getSourceType(),
                feed.getFeedUrl(), codec.scraperConfig(feed));
    }

    /** Ersetzt alle Einstellungen des Abos. Wirkt auf neue Artikel; vorhandene ändert {@link #reprocess}. */
    @Transactional
    public FeedSettings update(Long feedId, FeedSettings settings) {
        Feed feed = feedService.get(feedId);
        Normalized n = normalize(settings, feed.getSourceType());
        Map<String, Object> general = new HashMap<>();
        general.put("customTitle", settings.customTitle());
        general.put("folderId", settings.folderId());
        feedService.update(feedId, general);
        feed.setFetchIntervalMinutes(settings.fetchIntervalMinutes());
        feed.setPaused(settings.paused());
        feed.setUserAgent(n.userAgent());
        feed.setFullText(settings.fullText());
        feed.setContentSelector(n.contentSelector());
        feed.setRemoveSelectors(n.removeSelectors().isEmpty() ? null : String.join("\n", n.removeSelectors()));
        feed.setRewriteRules(codec.writeRewriteRules(n.rewriteRules()));
        if (feed.getSourceType() == SourceType.WEB) {
            String scraper = codec.writeScraperConfig(n.scraper());
            if (!scraper.equals(feed.getScraperConfig())) {
                feed.setScraperConfig(scraper);
                // Neue Selektoren: beim nächsten Abruf die Seite vollständig neu laden
                feed.setEtag(null);
                feed.setLastModified(null);
            }
        }
        return get(feedId);
    }

    /** Wendet einen Entwurf der Einstellungen auf den neuesten Artikel an, ohne zu speichern (FA-E.6.4). */
    public Preview preview(Long feedId, FeedSettings draft) {
        Feed feed = feedService.get(feedId);
        Normalized n = normalize(draft, feed.getSourceType());
        FeedProcessing processing = new FeedProcessing(draft.fullText(), n.contentSelector(), n.removeSelectors(),
                n.rewriteRules(), n.userAgent());
        Article article = articles.findLatestByFeed(feedId, Limit.of(1)).stream().findFirst()
                .orElseThrow(() -> ApiException.unprocessable("Dieses Abo hat noch keine Artikel für eine Vorschau."));
        String fullText = processing.fullText() ? fullTextLoader.load(article.getLink(), processing) : null;
        String sourceContent = article.getSourceContent();
        ContentProcessor.Result result = processor.process(processing, article.getSourceTitle(), sourceContent,
                fullText, article.getImageUrl(), article.getLink());
        return new Preview(article.getId(), article.getLink(),
                new Version(article.getSourceTitle(), sourceContent, ReadingTime.ofHtml(sourceContent)),
                new Version(result.title(), result.content(), result.readingTimeMinutes()),
                processing.fullText(), fullText != null);
    }

    /**
     * Verarbeitet die gespeicherten Artikel des Abos mit den aktuellen Einstellungen neu (FA-E.6.4).
     * Lesestatus, Stern und Speicherordner bleiben. Mit „Volltext laden“ werden die Seiten der neuesten
     * {@value #MAX_REPROCESS_FULL_TEXTS} Artikel neu geladen, ältere behalten ihren gespeicherten Volltext.
     *
     * @return Anzahl der verarbeiteten Artikel
     */
    public int reprocess(Long feedId) {
        Feed feed = feedService.get(feedId);
        FeedProcessing processing = codec.processing(feed);
        List<Object[]> rows = articles.findIdsAndLinksByFeed(feedId);
        Map<Long, String> fullTexts = Map.of();
        if (processing.fullText()) {
            Map<Long, String> links = new LinkedHashMap<>();
            for (Object[] row : rows) {
                if (links.size() >= MAX_REPROCESS_FULL_TEXTS) {
                    break;
                }
                if (row[1] != null) {
                    links.put((Long) row[0], (String) row[1]);
                }
            }
            fullTexts = fullTextLoader.loadAll(links, processing);
        }
        List<Long> ids = new ArrayList<>(rows.size());
        rows.forEach(r -> ids.add((Long) r[0]));
        Map<Long, String> loaded = fullTexts;
        int count = 0;
        for (int i = 0; i < ids.size(); i += BATCH) {
            List<Long> chunk = ids.subList(i, Math.min(ids.size(), i + BATCH));
            Integer done = tx.execute(status -> {
                Feed current = feeds.findById(feedId).orElse(null);
                if (current == null) {
                    return 0; // inzwischen abbestellt
                }
                FeedProcessing p = codec.processing(current);
                List<Article> batch = articles.findAllByIdIn(chunk);
                for (Article article : batch) {
                    String text = loaded.get(article.getId());
                    if (text != null) {
                        article.setFullText(text);
                    }
                    ingest.process(article, article.getSourceTitle(), article.getSourceContent(), p);
                }
                return batch.size();
            });
            count += done == null ? 0 : done;
        }
        return count;
    }

    private record Normalized(String userAgent, String contentSelector, List<String> removeSelectors,
                              List<RewriteRule> rewriteRules, ScraperConfig scraper) {
    }

    private static Normalized normalize(FeedSettings s, SourceType sourceType) {
        try {
            if (s.fetchIntervalMinutes() != null && !INTERVALS.contains(s.fetchIntervalMinutes())) {
                throw new IllegalArgumentException("Ungültiges Abrufintervall.");
            }
            String userAgent = TextUtils.blankToNull(s.userAgent());
            if (userAgent != null && (userAgent.length() > 500 || !userAgent.matches("[\\x20-\\x7E]+"))) {
                throw new IllegalArgumentException(
                        "Der User-Agent darf höchstens 500 Zeichen lang sein und nur ASCII-Zeichen enthalten.");
            }
            String contentSelector = TextUtils.blankToNull(s.contentSelector());
            if (contentSelector != null) {
                Selectors.parse(contentSelector);
            }
            List<String> remove = s.removeSelectors().stream()
                    .filter(v -> v != null && !v.isBlank()).map(String::strip).distinct().toList();
            if (remove.size() > MAX_SELECTORS) {
                throw new IllegalArgumentException("Höchstens " + MAX_SELECTORS + " Selektoren zum Entfernen.");
            }
            remove.forEach(Selectors::parse);
            if (String.join("\n", remove).length() > 2000) {
                throw new IllegalArgumentException("Die Selektoren zum Entfernen sind zusammen zu lang.");
            }
            if (s.rewriteRules().size() > MAX_REWRITE_RULES) {
                throw new IllegalArgumentException("Höchstens " + MAX_REWRITE_RULES + " Umschreib-Regeln.");
            }
            List<RewriteRule> rules = new ArrayList<>();
            for (RewriteRule rule : s.rewriteRules()) {
                rules.add(normalize(rule));
            }
            ScraperConfig scraper = null;
            if (sourceType == SourceType.WEB) {
                WebFeedParser.validate(s.scraper());
                scraper = WebFeedService.normalize(s.scraper());
            }
            return new Normalized(userAgent, contentSelector, remove, rules, scraper);
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest(e.getMessage());
        }
    }

    private static RewriteRule normalize(RewriteRule rule) {
        if (rule == null || rule.type() == null) {
            throw new IllegalArgumentException("Jede Umschreib-Regel braucht eine Art.");
        }
        return switch (rule.type()) {
            case REMOVE -> {
                Selectors.parse(rule.selector());
                yield new RewriteRule(rule.type(), rule.selector().strip(), null, null, null);
            }
            case REPLACE -> {
                if (rule.target() == null) {
                    throw new IllegalArgumentException("Bitte angeben, ob Titel oder Inhalt ersetzt wird.");
                }
                if (rule.pattern() == null || rule.pattern().isEmpty()) {
                    throw new IllegalArgumentException("Jede Ersetzung braucht einen regulären Ausdruck.");
                }
                if (rule.pattern().length() > MAX_PATTERN
                        || (rule.replacement() != null && rule.replacement().length() > MAX_PATTERN)) {
                    throw new IllegalArgumentException("Muster und Ersatz dürfen höchstens " + MAX_PATTERN
                            + " Zeichen lang sein.");
                }
                try {
                    Pattern.compile(rule.pattern());
                } catch (PatternSyntaxException e) {
                    throw new IllegalArgumentException("Ungültiger regulärer Ausdruck: " + e.getDescription());
                }
                yield new RewriteRule(rule.type(), null, rule.target(), rule.pattern(),
                        rule.replacement() == null ? "" : rule.replacement());
            }
            case INSERT_IMAGE -> new RewriteRule(rule.type(), null, null, null, null);
        };
    }
}
