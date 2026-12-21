package de.example.reader.service;

import de.example.reader.domain.ActionType;
import de.example.reader.domain.Article;
import de.example.reader.domain.ConditionField;
import de.example.reader.domain.ConditionOperator;
import de.example.reader.domain.Feed;
import de.example.reader.domain.MatchMode;
import de.example.reader.domain.RuleScope;
import de.example.reader.domain.SourceType;
import de.example.reader.opml.OpmlExportService;
import de.example.reader.opml.OpmlImportReport;
import de.example.reader.opml.OpmlImportService;
import de.example.reader.process.RewriteRule;
import de.example.reader.process.RewriteRule.Target;
import de.example.reader.process.RewriteRule.Type;
import de.example.reader.process.ScraperConfig;
import de.example.reader.rules.RuleDefinition;
import de.example.reader.rules.RuleService;
import de.example.reader.support.Fixtures;
import de.example.reader.support.IntegrationTest;
import mockwebserver3.MockResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Feed-Werkzeuge aus Meilenstein E2: Web-Feeds, Einstellungen je Feed, Lesezeit. */
class FeedToolsTest extends IntegrationTest {

    private static final ScraperConfig SCRAPER = new ScraperConfig("article.teaser", "h2", "a.more",
            "time, .datum", "dd.MM.yyyy", "p.lead", "img");

    @Autowired
    FeedService feedService;
    @Autowired
    WebFeedService webFeedService;
    @Autowired
    FeedSettingsService settingsService;
    @Autowired
    FeedRefreshService refreshService;
    @Autowired
    ArticleService articleService;
    @Autowired
    RuleService ruleService;
    @Autowired
    OpmlExportService opmlExport;
    @Autowired
    OpmlImportService opmlImport;

    private List<Article> articlesOf(Feed feed) {
        return inTx(() -> articleRepository.findAllWithFeed(articleRepository.findIdsByFeed(feed.getId())));
    }

    private static FeedSettings with(FeedSettings s, boolean fullText, List<String> remove, List<RewriteRule> rules) {
        return new FeedSettings(s.title(), s.customTitle(), s.folderId(), s.fetchIntervalMinutes(), s.paused(),
                s.userAgent(), fullText, s.contentSelector(), remove, rules, s.sourceType(), s.feedUrl(), s.scraper());
    }

    @Test
    void webFeedPreviewSubscribeAndRefresh() {
        String[] page = {Fixtures.text("web-news.html")};
        serve("/aktuelles/", () -> new MockResponse.Builder().code(200)
                .addHeader("Content-Type", "text/html; charset=utf-8").body(page[0]).build());

        WebFeedService.Preview preview = webFeedService.preview(url("/aktuelles/"), SCRAPER);
        assertThat(preview.total()).isEqualTo(4);
        assertThat(preview.valid()).isEqualTo(3);
        assertThat(preview.items().get(1).link()).isEqualTo(url("/aktuelles/aktuelles/wasserzaehler?x=1&y=2"));
        assertThat(preview.items().get(2).missing()).containsExactly("Link");

        Feed feed = webFeedService.subscribe(url("/aktuelles/"), null, SCRAPER);
        assertThat(feed.getSourceType()).isEqualTo(SourceType.WEB);
        assertThat(feed.getTitle()).isEqualTo("Stadtwerke – Aktuelles");
        assertThat(articlesOf(feed)).hasSize(3)
                .allSatisfy(a -> assertThat(a.getReadingTimeMinutes()).isEqualTo(1));
        assertThatThrownBy(() -> webFeedService.subscribe(url("/aktuelles/"), null, SCRAPER))
                .isInstanceOf(ApiException.class).hasMessageContaining("bereits");

        // Neuer Eintrag oben auf der Seite
        page[0] = page[0].replace("<main>", """
                <main><article class="teaser"><h2>Fernwärme wird günstiger</h2>
                <a class="more" href="/fernwaerme">Mehr</a></article>""");
        RefreshOutcome outcome = refreshService.refresh(feed.getId());
        assertThat(outcome.status()).isEqualTo("OK");
        assertThat(outcome.newArticles()).isEqualTo(1);

        // Defekte Selektoren in der Datenbank führen zu einer Fehlermeldung am Abo
        jdbc.update("update feed set scraper_config = '{}' where id = ?", feed.getId());
        RefreshOutcome broken = refreshService.refresh(feed.getId());
        assertThat(broken.status()).isEqualTo("ERROR");
        assertThat(broken.error()).contains("Selektor");
    }

    @Test
    void webFeedNeedsAtLeastOneCompleteEntry() {
        serve("/leer", "web-news.html", "text/html");
        ScraperConfig wrong = new ScraperConfig("li.gibt-es-nicht", "h2", "a", null, null, null, null);
        assertThat(webFeedService.preview(url("/leer"), wrong).items()).isEmpty();
        assertThatThrownBy(() -> webFeedService.subscribe(url("/leer"), null, wrong))
                .isInstanceOf(ApiException.class).hasMessageContaining("kein vollständiger Eintrag");
        assertThatThrownBy(() -> webFeedService.preview(url("/leer"),
                new ScraperConfig("li", "", "a", null, null, null, null)))
                .isInstanceOf(ApiException.class).hasMessageContaining("„Titel“");
    }

    @Test
    void settingsPreviewAndReprocessKeepReadAndStarState() {
        serve("/feed", "rss20.xml", "application/rss+xml");
        Feed feed = feedService.subscribe(url("/feed"), null);
        Article haus = articlesOf(feed).stream().filter(a -> "blog-1".equals(a.getGuid())).findFirst().orElseThrow();
        assertThat(haus.getContent()).contains("<img");
        articleService.markRead(List.of(haus.getId()), true);
        articleService.star(haus.getId(), true);

        FeedSettings current = settingsService.get(feed.getId());
        assertThat(current.sourceType()).isEqualTo(SourceType.FEED);
        assertThat(current.removeSelectors()).isEmpty();
        FeedSettings draft = with(current, false, List.of("img"), List.of(
                new RewriteRule(Type.REPLACE, null, Target.TITLE, "^Häuser", "Gebäude"),
                new RewriteRule(Type.REPLACE, null, Target.CONTENT, "staunt", "wundert sich")));

        FeedSettingsService.Preview preview = settingsService.preview(feed.getId(), draft);
        assertThat(preview.articleId()).isEqualTo(haus.getId());
        assertThat(preview.before().title()).isEqualTo("Häuser aus dem 3D-Drucker");
        assertThat(preview.after().title()).isEqualTo("Gebäude aus dem 3D-Drucker");
        assertThat(preview.after().content()).doesNotContain("<img").contains("wundert sich");
        // Die Vorschau speichert nichts
        assertThat(settingsService.get(feed.getId()).removeSelectors()).isEmpty();

        FeedSettings saved = settingsService.update(feed.getId(), draft);
        assertThat(saved.removeSelectors()).containsExactly("img");
        assertThat(saved.rewriteRules()).hasSize(2);
        assertThat(settingsService.reprocess(feed.getId())).isEqualTo(2);

        Article after = reload(haus.getId());
        assertThat(after.getTitle()).isEqualTo("Gebäude aus dem 3D-Drucker");
        assertThat(after.getContent()).doesNotContain("<img").contains("wundert sich");
        assertThat(after.getOriginalTitle()).isEqualTo("Häuser aus dem 3D-Drucker");
        assertThat(after.isRead()).isTrue();
        assertThat(after.isStarred()).isTrue();

        // Ein erneuter Abruf mit unverändertem Feed lässt die bearbeitete Fassung stehen
        refreshService.refresh(feed.getId());
        assertThat(reload(haus.getId()).getTitle()).isEqualTo("Gebäude aus dem 3D-Drucker");

        // Zurücksetzen stellt den Feed-Inhalt wieder her
        settingsService.update(feed.getId(), with(saved, false, List.of(), List.of()));
        settingsService.reprocess(feed.getId());
        Article restored = reload(haus.getId());
        assertThat(restored.getTitle()).isEqualTo("Häuser aus dem 3D-Drucker");
        assertThat(restored.getContent()).contains("<img");
        assertThat(restored.getOriginalTitle()).isNull();
        assertThat(restored.getFeedContent()).isNull();
    }

    @Test
    void fullTextIsLoadedForNewArticlesAndOnReprocess() {
        String feedXml = Fixtures.text("rss20.xml").replace("https://blog.example.org/haeuser", url("/haeuser"));
        AtomicReference<String> body = new AtomicReference<>(feedXml);
        serve("/feed", () -> new MockResponse.Builder().code(200).body(body.get()).build());
        serve("/haeuser", "article-page.html", "text/html; charset=utf-8");
        Feed feed = feedService.subscribe(url("/feed"), null);

        FeedSettings settings = with(settingsService.get(feed.getId()), true, List.of(".ad"), List.of());
        FeedSettingsService.Preview preview = settingsService.preview(feed.getId(), settings);
        assertThat(preview.fullTextRequested()).isTrue();
        assertThat(preview.fullTextLoaded()).isTrue();
        assertThat(preview.after().content()).contains("Kritiker weisen").doesNotContain("Anzeige");

        settingsService.update(feed.getId(), settings);
        settingsService.reprocess(feed.getId());
        Article haus = articlesOf(feed).stream().filter(a -> "blog-1".equals(a.getGuid())).findFirst().orElseThrow();
        assertThat(haus.getContent()).contains("Kritiker weisen").doesNotContain("Toller Artikel");
        assertThat(haus.getFeedContent()).contains("Die Bauindustrie staunt.");
        // Der Kernel-Artikel hat keine ladbare Seite und behält den Feed-Inhalt
        Article kernel = articlesOf(feed).stream().filter(a -> !"blog-1".equals(a.getGuid())).findFirst().orElseThrow();
        assertThat(kernel.getContent()).contains("Rust-Treiber");

        // Neuer Artikel beim Abruf: Volltext wird vor dem Speichern geladen
        serve("/neu", "article-page.html", "text/html; charset=utf-8");
        body.set(feedXml.replace("<item>", "<item><title>Neu</title><link>" + url("/neu")
                + "</link><guid>neu</guid><description>Anriss</description></item><item>"));
        assertThat(refreshService.refresh(feed.getId()).newArticles()).isEqualTo(1);
        Article neu = articlesOf(feed).stream().filter(a -> "neu".equals(a.getGuid())).findFirst().orElseThrow();
        assertThat(neu.getContent()).contains("Kritiker weisen");
        assertThat(neu.getFullText()).contains("Kritiker weisen");
        assertThat(neu.getReadingTimeMinutes()).isEqualTo(1);
    }

    @Test
    void rejectsInvalidSettings() {
        serve("/feed", "rss20.xml", "application/rss+xml");
        Feed feed = feedService.subscribe(url("/feed"), null);
        FeedSettings s = settingsService.get(feed.getId());
        assertThatThrownBy(() -> settingsService.update(feed.getId(), new FeedSettings(null, null, null, 7, false,
                null, false, null, List.of(), List.of(), null, null, null)))
                .isInstanceOf(ApiException.class).hasMessageContaining("Abrufintervall");
        assertThatThrownBy(() -> settingsService.update(feed.getId(), with(s, false, List.of("div[["), List.of())))
                .hasMessageContaining("Ungültiger CSS-Selektor");
        assertThatThrownBy(() -> settingsService.update(feed.getId(), with(s, false, List.of(),
                List.of(new RewriteRule(Type.REPLACE, null, Target.TITLE, "(", "")))))
                .hasMessageContaining("regulärer Ausdruck");
        assertThatThrownBy(() -> settingsService.update(feed.getId(), with(s, false, List.of(),
                List.of(new RewriteRule(Type.REPLACE, null, null, "a", "")))))
                .hasMessageContaining("Titel oder Inhalt");
        assertThatThrownBy(() -> settingsService.update(feed.getId(), with(s, false, List.of(),
                List.of(new RewriteRule(null, null, null, null, null)))))
                .hasMessageContaining("Art");
        assertThatThrownBy(() -> settingsService.update(feed.getId(), new FeedSettings(null, null, null, null, false,
                "Bötchen/1.0", false, null, List.of(), List.of(), null, null, null)))
                .hasMessageContaining("User-Agent");
        assertThatThrownBy(() -> settingsService.preview(feedRepository.save(new Feed("https://leer.example.invalid",
                Instant.now())).getId(), s)).hasMessageContaining("noch keine Artikel");
    }

    @Test
    void pausedFeedsAndOwnIntervals() {
        serve("/a", "rss20.xml", "application/rss+xml");
        serve("/b", "atom10.xml", "application/atom+xml");
        Feed a = feedService.subscribe(url("/a"), null);
        Feed b = feedService.subscribe(url("/b"), null);
        FeedSettings sa = settingsService.get(a.getId());
        settingsService.update(a.getId(), new FeedSettings(null, "Eigener Name", null, null, true, "MeinBot/1.0",
                false, null, List.of(), List.of(), null, null, null));
        FeedSettings sb = settingsService.get(b.getId());
        settingsService.update(b.getId(), new FeedSettings(null, null, null, 1440, false, null, false, null,
                List.of(), List.of(), null, null, null));
        assertThat(settingsService.get(a.getId()).customTitle()).isEqualTo("Eigener Name");
        assertThat(sa.paused()).isFalse();
        assertThat(sb.fetchIntervalMinutes()).isNull();

        // Vor 2 Stunden abgerufen: mit dem App-Intervall von 30 Minuten wäre b fällig, mit 24 Stunden nicht
        jdbc.update("update feed set last_fetched_at = ?", java.sql.Timestamp.from(
                Instant.now().minus(Duration.ofHours(2))));
        assertThat(refreshService.refreshDueFeeds()).isZero();
        jdbc.update("update feed set paused = false, fetch_interval_minutes = 60 where id = ?", a.getId());
        assertThat(refreshService.refreshDueFeeds()).isEqualTo(1);
        assertThat(settingsService.get(a.getId()).userAgent()).isEqualTo("MeinBot/1.0");
    }

    @Test
    void webFeedsSurviveOpmlExportAndImport() throws InterruptedException {
        serve("/aktuelles/", "web-news.html", "text/html; charset=utf-8");
        Feed feed = webFeedService.subscribe(url("/aktuelles/"), null, SCRAPER);
        String xml = new String(opmlExport.export(), StandardCharsets.UTF_8);
        assertThat(xml).contains("xmlns:reader=\"" + OpmlExportService.NAMESPACE + "\"")
                .contains("reader:type=\"web\"")
                .contains("reader:itemSelector=\"article.teaser\"")
                .contains("reader:dateFormat=\"dd.MM.yyyy\"");

        feedService.delete(feed.getId());
        OpmlImportReport report = opmlImport.importOpml(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
        assertThat(report.created()).isEqualTo(1);
        Feed imported = inTx(() -> feedRepository.findByFeedUrl(url("/aktuelles/"))).orElseThrow();
        assertThat(imported.getSourceType()).isEqualTo(SourceType.WEB);
        assertThat(settingsService.get(imported.getId()).scraper()).isEqualTo(SCRAPER);
        // Der Import ruft neue Abos im Hintergrund ab
        long deadline = System.currentTimeMillis() + 10_000;
        while (articleRepository.findIdsByFeed(imported.getId()).size() < 3 && System.currentTimeMillis() < deadline) {
            Thread.sleep(50);
        }
        assertThat(articleRepository.findIdsByFeed(imported.getId())).hasSize(3);

        // Ungültige Selektoren in einer fremden Datei landen in der Fehlerliste
        String broken = xml.replace("reader:titleSelector=\"h2\"", "reader:titleSelector=\"h2[[\"")
                .replace(url("/aktuelles/"), "https://andere.example.invalid/");
        OpmlImportReport second = opmlImport.importOpml(new ByteArrayInputStream(broken.getBytes(StandardCharsets.UTF_8)));
        assertThat(second.failed()).singleElement().satisfies(i -> assertThat(i.reason()).contains("Selektor"));
    }

    @Test
    void ruleOnReadingTime() {
        serve("/feed", "rss20.xml", "application/rss+xml");
        feedService.subscribe(url("/feed"), null);
        jdbc.update("update article set reading_time_minutes = 12 where guid = 'blog-1'");
        var rule = ruleService.create(new RuleDefinition("Lang", true, RuleScope.ALL, null, MatchMode.ALL, false,
                List.of(new RuleDefinition.Condition(ConditionField.READING_TIME,
                        ConditionOperator.LONGER_THAN_MINUTES, "10")),
                List.of(new RuleDefinition.Action(ActionType.STAR, null, null))));
        assertThat(ruleService.test(rule.getId()).matches()).singleElement()
                .satisfies(m -> assertThat(m.title()).isEqualTo("Häuser aus dem 3D-Drucker"));
        assertThatThrownBy(() -> ruleService.test(new RuleDefinition("x", true, RuleScope.ALL, null, MatchMode.ALL,
                false, List.of(new RuleDefinition.Condition(ConditionField.READING_TIME,
                ConditionOperator.LONGER_THAN_MINUTES, "0")), List.of())))
                .hasMessageContaining("Minuten");
    }

    @Test
    void migrationComputesReadingTimeForExistingArticles() throws Exception {
        Feed feed = feed("https://alt.example.invalid/feed", "Alt", null);
        Article longOne = article(feed, "Lang", "kurz", Instant.now());
        Article empty = article(feed, "Leer", null, Instant.now());
        jdbc.update("update article set content = ? where id = ?", "<p>" + "wort ".repeat(450) + "</p>",
                longOne.getId());
        jdbc.update("update article set reading_time_minutes = null");
        try (var connection = jdbc.getDataSource().getConnection()) {
            new db.migration.V4__reading_time().migrate(new org.flywaydb.core.api.migration.Context() {
                @Override
                public org.flywaydb.core.api.configuration.Configuration getConfiguration() {
                    return null;
                }

                @Override
                public java.sql.Connection getConnection() {
                    return connection;
                }
            });
        }
        assertThat(reload(longOne.getId()).getReadingTimeMinutes()).isEqualTo(3);
        assertThat(reload(empty.getId()).getReadingTimeMinutes()).isNull();
    }
}
