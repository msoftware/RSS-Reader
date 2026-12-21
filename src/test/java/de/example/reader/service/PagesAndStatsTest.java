package de.example.reader.service;

import de.example.reader.domain.Article;
import de.example.reader.domain.ArticleOrigin;
import de.example.reader.domain.Feed;
import de.example.reader.domain.FeedFolder;
import de.example.reader.domain.SaveFolder;
import de.example.reader.search.SearchQuery;
import de.example.reader.search.SearchService;
import de.example.reader.support.IntegrationTest;
import mockwebserver3.MockResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Meilenstein E3: Webseiten speichern (Abschnitt 10.4) und Feed-Statistiken (Abschnitt 10.8). */
class PagesAndStatsTest extends IntegrationTest {

    @Autowired
    PageService pageService;
    @Autowired
    ArticleService articleService;
    @Autowired
    SaveFolderService saveFolderService;
    @Autowired
    SubscriptionService subscriptionService;
    @Autowired
    RetentionService retentionService;
    @Autowired
    SearchService searchService;
    @Autowired
    FeedService feedService;
    @Autowired
    FeedRefreshService refreshService;
    @Autowired
    FeedStatsService statsService;
    @Autowired
    SettingsService settings;

    private List<Long> pageIds() {
        return articleService.list(new ArticleQuery(null, null, null, false, "PAGE", true, false, "newest", null, 50))
                .rows().stream().map(r -> r.id()).toList();
    }

    @Test
    void savesPageWithMetadataAndMainText() {
        serve("/magazin/waermepumpe", "saved-page.html", "text/html; charset=utf-8");
        SaveFolder later = saveFolderService.create("Später lesen");

        PageService.SaveResult result = pageService.save(url("/magazin/waermepumpe"), "Eigener Titel",
                List.of(later.getId()));
        Article page = result.page().article();
        assertThat(result.existing()).isFalse();
        assertThat(result.error()).isNull();
        assertThat(result.feeds()).singleElement().satisfies(f -> assertThat(f.url()).isEqualTo(url("/feed.xml")));
        assertThat(page.getOrigin()).isEqualTo(ArticleOrigin.PAGE);
        assertThat(page.getFeed()).isNull();
        // Metadaten der Seite haben Vorrang vor dem Ersatztitel
        assertThat(page.getTitle()).isEqualTo("Wärmepumpen im Altbau");
        assertThat(page.getAuthor()).isEqualTo("Erika Beispiel");
        assertThat(page.getPublishedAt()).isEqualTo(Instant.parse("2026-11-30T07:15:00Z"));
        assertThat(page.getImageUrl()).isEqualTo(url("/bilder/waermepumpe.jpg"));
        assertThat(page.getFeedTitle()).isEqualTo(URI.create(url("/")).getHost());
        assertThat(page.getContent()).contains("Heizlastberechnung").doesNotContain("tracking", "Impressum", "Themen");
        // Die Überschrift mit dem Titel steht nicht noch einmal im Text
        assertThat(page.getContent()).doesNotContain("<h1");
        assertThat(page.getSummary()).startsWith("Viele Hausbesitzer");
        assertThat(page.getReadingTimeMinutes()).isEqualTo(1);
        assertThat(page.isRead()).isFalse();
        assertThat(result.page().saveFolderIds()).containsExactly(later.getId());

        // „Gespeicherte Seiten“, Speicherordner und Suche – aber nicht „Alle Artikel“
        assertThat(pageIds()).containsExactly(page.getId());
        assertThat(articleService.list(new ArticleQuery(null, null, later.getId(), false, null, true, false,
                "newest", null, 50)).rows()).extracting(r -> r.id()).containsExactly(page.getId());
        assertThat(articleService.list(new ArticleQuery(null, null, null, false, null, false, false, "newest",
                null, 50)).rows()).isEmpty();
        assertThat(searchService.search(new SearchQuery("Heizlastberechnung", null, null, false, false,
                "relevance", 0, 20)).hits()).extracting(h -> h.article().id()).containsExactly(page.getId());
        assertThat(subscriptionService.counts().pages()).isEqualTo(1);
        assertThatThrownBy(() -> articleService.list(new ArticleQuery(null, null, null, false, "FEED", true,
                false, "newest", null, 50))).isInstanceOf(ApiException.class);

        // Noch einmal speichern: kein Duplikat, der neue Ordner kommt dazu
        SaveFolder other = saveFolderService.create("Energie");
        PageService.SaveResult again = pageService.save(url("/magazin/waermepumpe"), null, List.of(other.getId()));
        assertThat(again.existing()).isTrue();
        assertThat(again.page().article().getId()).isEqualTo(page.getId());
        assertThat(again.page().saveFolderIds()).containsExactlyInAnyOrder(later.getId(), other.getId());

        // Nie von der Aufbewahrung betroffen, auch gelesen, alt und ohne Speicherordner
        articleService.setSaveFolders(page.getId(), List.of());
        articleService.markRead(List.of(page.getId()), true);
        Instant old = Instant.now().minus(Duration.ofDays(400));
        jdbc.update("update article set published_at = ?, fetched_at = ? where id = ?",
                java.sql.Timestamp.from(old), java.sql.Timestamp.from(old), page.getId());
        retentionService.cleanup(0);
        assertThat(articleRepository.findById(page.getId())).isPresent();
    }

    @Test
    void unreachablePageIsSavedAndCanBeRefetched() {
        AtomicReference<Integer> code = new AtomicReference<>(503);
        serve("/kaputt", () -> code.get() == 200
                ? new MockResponse.Builder().code(200).addHeader("Content-Type", "text/html")
                        .body(de.example.reader.support.Fixtures.text("saved-page.html")).build()
                : new MockResponse.Builder().code(code.get()).build());

        PageService.SaveResult result = pageService.save(url("/kaputt"), "Mein Titel", List.of());
        Article page = result.page().article();
        assertThat(result.error()).isNotBlank();
        assertThat(page.isFetchFailed()).isTrue();
        assertThat(page.getTitle()).isEqualTo("Mein Titel");
        assertThat(page.getLink()).isEqualTo(url("/kaputt"));
        assertThat(page.getContent()).isNull();

        // Ohne Titel dient die Adresse als Titel
        serve("/weg", () -> new MockResponse.Builder().code(404).build());
        assertThat(pageService.save(url("/weg"), " ", List.of()).page().article().getTitle())
                .isEqualTo(url("/weg"));

        assertThatThrownBy(() -> pageService.refetch(page.getId()))
                .isInstanceOf(ApiException.class).hasMessageContaining("nicht laden");
        articleService.star(page.getId(), true);
        articleService.markRead(List.of(page.getId()), true);

        code.set(200);
        Article refetched = pageService.refetch(page.getId()).article();
        assertThat(refetched.isFetchFailed()).isFalse();
        assertThat(refetched.getTitle()).isEqualTo("Wärmepumpen im Altbau");
        assertThat(refetched.getContent()).contains("Heizlastberechnung");
        assertThat(refetched.isStarred()).isTrue();
        assertThat(refetched.isRead()).isTrue();

        pageService.delete(page.getId());
        assertThat(articleRepository.findById(page.getId())).isEmpty();
        assertThatThrownBy(() -> pageService.delete(page.getId()))
                .isInstanceOf(ApiException.class).hasMessageContaining("nicht gefunden");
    }

    @Test
    void rejectsInvalidInputAndFeedArticles() {
        assertThatThrownBy(() -> pageService.save("ftp://example.org/x", null, List.of()))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> pageService.save("https://example.org/x", null, List.of(987654L)))
                .isInstanceOf(ApiException.class).hasMessageContaining("Speicherordner");
        Feed feed = feed("https://example.org/feed.xml", "Feed", null);
        Article article = article(feed, "Aus dem Feed", "Text", Instant.now());
        assertThatThrownBy(() -> pageService.refetch(article.getId())).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> pageService.delete(article.getId())).isInstanceOf(ApiException.class);
        assertThat(articleRepository.findById(article.getId())).isPresent();
    }

    private static String rss(Instant... dates) {
        StringBuilder items = new StringBuilder();
        for (int i = 0; i < dates.length; i++) {
            items.append("<item><guid>n-").append(i).append("</guid><title>Nachricht ").append(i)
                    .append("</title><link>https://example.org/n/").append(i).append("</link><pubDate>")
                    .append(DateTimeFormatter.RFC_1123_DATE_TIME.withLocale(Locale.ENGLISH)
                            .format(dates[i].atZone(ZoneId.of("UTC"))))
                    .append("</pubDate><description>Text</description></item>");
        }
        return "<?xml version=\"1.0\"?><rss version=\"2.0\"><channel><title>Nachrichten</title>"
                + "<link>https://example.org/</link>" + items + "</channel></rss>";
    }

    @Test
    void statisticsSurviveRetentionAndShowStatus() {
        Instant now = Instant.now();
        String[] body = {rss(now.minus(Duration.ofHours(1)), now.minus(Duration.ofDays(2)), now.minus(Duration.ofDays(3)))};
        AtomicReference<Integer> code = new AtomicReference<>(200);
        serve("/nachrichten.xml", () -> new MockResponse.Builder().code(code.get())
                .addHeader("Content-Type", "application/rss+xml").body(body[0]).build());
        FeedFolder folder = folder("News");
        Feed feed = feedService.subscribe(url("/nachrichten.xml"), folder.getId());
        List<Long> ids = articleRepository.findIdsByFeed(feed.getId());
        assertThat(ids).hasSize(3);

        // Ein Abo, dessen letzter Artikel lange zurückliegt
        Feed sleepy = feed("https://example.org/alt.xml", "Eingeschlafen", null);
        article(sleepy, "Uralt", "Text", now.minus(Duration.ofDays(120)));

        // Aufklappen und Original öffnen zählt je Artikel einmal
        assertThat(statsService.recordOpened(List.of(ids.get(0), ids.get(1)))).isEqualTo(2);
        assertThat(statsService.recordOpened(List.of(ids.get(0)))).isZero();
        articleService.star(ids.get(2), true);

        FeedStatsService.FeedStat stat = stat(feed);
        assertThat(stat.articlesPerWeek()).isEqualTo(0.8);
        assertThat(stat.openedPercent()).isEqualTo(67);
        assertThat(stat.unread()).isEqualTo(3);
        assertThat(stat.starredOrSaved()).isEqualTo(1);
        assertThat(stat.status()).isEqualTo(FeedStatsService.Status.OK);
        assertThat(stat.folderName()).isEqualTo("News");
        assertThat(stat.lastArticleAt()).isAfter(now.minus(Duration.ofHours(2)));
        assertThat(stat(sleepy).status()).isEqualTo(FeedStatsService.Status.INACTIVE);
        assertThat(stat(sleepy).openedPercent()).isNull();

        List<FeedStatsService.DailyCount> daily = statsService.daily(30, null);
        assertThat(daily).hasSize(30);
        assertThat(daily.getLast().day()).isEqualTo(LocalDate.now());
        assertThat(daily.stream().mapToLong(FeedStatsService.DailyCount::newArticles).sum()).isEqualTo(3);
        assertThat(statsService.daily(7, folder.getId()).stream()
                .mapToLong(FeedStatsService.DailyCount::newArticles).sum()).isEqualTo(3);
        FeedFolder empty = folder("Leer");
        assertThat(statsService.daily(7, empty.getId())).allSatisfy(d -> assertThat(d.newArticles()).isZero());
        assertThatThrownBy(() -> statsService.daily(0, null)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> statsService.daily(30, 987654L)).isInstanceOf(ApiException.class);

        // FA-E.8.3: Die Aufbewahrung löscht die Artikel, die Zahlen bleiben
        settings.update(Map.of("retentionDays", 1));
        articleService.markRead(ids, true);
        Instant old = now.minus(Duration.ofDays(10));
        jdbc.update("update article set fetched_at = ? where feed_id = ?", java.sql.Timestamp.from(old), feed.getId());
        jdbc.update("update article set published_at = ? where feed_id = ? and starred = false",
                java.sql.Timestamp.from(old), feed.getId());
        assertThat(retentionService.cleanup(0)).isEqualTo(2);
        FeedStatsService.FeedStat after = stat(feed);
        assertThat(after.articlesPerWeek()).isEqualTo(0.8);
        assertThat(after.openedPercent()).isEqualTo(67);
        assertThat(after.starredOrSaved()).isEqualTo(1);

        // Fehlerhaft seit dem ersten Fehlschlag, nach Erfolg wieder OK
        code.set(500);
        refreshService.refresh(feed.getId());
        Instant since = stat(feed).errorSince();
        assertThat(stat(feed).status()).isEqualTo(FeedStatsService.Status.ERROR);
        assertThat(since).isNotNull();
        assertThat(stat(feed).lastError()).isNotBlank();
        refreshService.refresh(feed.getId());
        assertThat(stat(feed).errorSince()).isEqualTo(since);
        code.set(200);
        refreshService.refresh(feed.getId());
        assertThat(stat(feed).status()).isEqualTo(FeedStatsService.Status.OK);
        assertThat(stat(feed).errorSince()).isNull();

        // Abbestellen entfernt auch die Zähler
        feedService.delete(feed.getId());
        assertThat(statsService.feeds()).extracting(FeedStatsService.FeedStat::feedId).containsExactly(sleepy.getId());
        assertThat(jdbc.queryForObject("select count(*) from feed_daily_stat", Integer.class)).isZero();
    }

    private FeedStatsService.FeedStat stat(Feed feed) {
        return statsService.feeds().stream().filter(s -> s.feedId().equals(feed.getId())).findFirst().orElseThrow();
    }
}
