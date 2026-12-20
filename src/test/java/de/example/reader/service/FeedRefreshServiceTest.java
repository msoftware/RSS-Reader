package de.example.reader.service;

import de.example.reader.domain.Article;
import de.example.reader.domain.Feed;
import de.example.reader.support.Fixtures;
import de.example.reader.support.IntegrationTest;
import mockwebserver3.MockResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FeedRefreshServiceTest extends IntegrationTest {

    @Autowired
    FeedService feedService;
    @Autowired
    FeedRefreshService refreshService;
    @Autowired
    ArticleService articleService;
    @Autowired
    SettingsService settingsService;

    @Test
    void refreshDoesNotDuplicateAndKeepsReadAndStarState() {
        String original = Fixtures.text("rss20.xml");
        String[] body = {original};
        serve("/feed", () -> new MockResponse.Builder().code(200).body(body[0]).build());
        Feed feed = feedService.subscribe(url("/feed"), null);
        assertThat(articleRepository.findIdsByFeed(feed.getId())).hasSize(2);
        Long hausId = articleRepository.findAll().stream()
                .filter(a -> "blog-1".equals(a.getGuid())).findFirst().orElseThrow().getId();
        articleService.markRead(List.of(hausId), true);
        articleService.star(hausId, true);

        RefreshOutcome same = refreshService.refresh(feed.getId());
        assertThat(same.status()).isEqualTo("OK");
        assertThat(same.newArticles()).isZero();

        body[0] = original.replace("Häuser aus dem 3D-Drucker", "Häuser aus dem 3D-Drucker (aktualisiert)");
        RefreshOutcome changed = refreshService.refresh(feed.getId());
        assertThat(changed.newArticles()).isZero();
        Article haus = reload(hausId);
        assertThat(haus.getTitle()).endsWith("(aktualisiert)");
        assertThat(haus.isRead()).isTrue();
        assertThat(haus.isStarred()).isTrue();
        assertThat(articleRepository.findIdsByFeed(feed.getId())).hasSize(2);
    }

    @Test
    void doesNotRecreateArticlesRemovedByRetention() {
        serve("/retention", "rss20.xml", "application/rss+xml");
        Feed feed = feedService.subscribe(url("/retention"), null);
        assertThat(articleRepository.findIdsByFeed(feed.getId())).hasSize(2);
        // Die Einträge im Fixture sind älter als 10 Tage
        settingsService.update(java.util.Map.of("retentionDays", 10));
        jdbc.update("delete from article where feed_id = ?", feed.getId());

        RefreshOutcome outcome = refreshService.refresh(feed.getId());
        assertThat(outcome.newArticles()).isZero();
        assertThat(articleRepository.findIdsByFeed(feed.getId())).isEmpty();

        // Beim ersten erfolgreichen Abruf (z. B. nach OPML-Import) kommen alle Einträge
        jdbc.update("update feed set last_success_at = null where id = ?", feed.getId());
        assertThat(refreshService.refresh(feed.getId()).newArticles()).isEqualTo(2);
    }

    @Test
    void usesEtagAndHandlesNotModified() {
        AtomicInteger calls = new AtomicInteger();
        serve("/etag", () -> calls.getAndIncrement() == 0
                ? new MockResponse.Builder().code(200).addHeader("ETag", "\"abc\"").body(Fixtures.text("atom10.xml")).build()
                : new MockResponse.Builder().code(304).build());
        Feed feed = feedService.subscribe(url("/etag"), null);
        assertThat(feedService.get(feed.getId()).getEtag()).isEqualTo("\"abc\"");
        assertThat(refreshService.refresh(feed.getId()).status()).isEqualTo("NOT_MODIFIED");
        assertThat(feedService.get(feed.getId()).getEtag()).isEqualTo("\"abc\"");
    }

    @Test
    void countsErrorsAndResetsOnSuccess() {
        boolean[] fail = {false};
        serve("/flaky", () -> fail[0]
                ? new MockResponse.Builder().code(500).build()
                : new MockResponse.Builder().code(200).body(Fixtures.text("rss091.xml")).build());
        Feed feed = feedService.subscribe(url("/flaky"), null);
        fail[0] = true;
        RefreshOutcome outcome = refreshService.refresh(feed.getId());
        assertThat(outcome.status()).isEqualTo("ERROR");
        refreshService.refresh(feed.getId());
        Feed failed = feedService.get(feed.getId());
        assertThat(failed.getErrorCount()).isEqualTo(2);
        assertThat(failed.getLastError()).isEqualTo("HTTP-Fehler 500 (Serverfehler)");

        fail[0] = false;
        refreshService.refresh(feed.getId());
        Feed ok = feedService.get(feed.getId());
        assertThat(ok.getErrorCount()).isZero();
        assertThat(ok.getLastError()).isNull();
    }

    @Test
    void brokenFeedDoesNotAffectOthers() {
        serve("/good", "rss20.xml", "application/rss+xml");
        Feed good = feedService.subscribe(url("/good"), null);
        Feed broken = feed(url("/broken"), "Kaputt", null);
        serve("/broken", "broken.xml", "application/xml");
        assertThat(refreshService.refresh(broken.getId()).status()).isEqualTo("ERROR");
        assertThat(refreshService.refresh(good.getId()).status()).isEqualTo("OK");
        assertThat(feedService.get(broken.getId()).getLastError()).startsWith("Kein gültiger");
    }

    @Test
    void permanentRedirectUpdatesFeedUrl() {
        serve("/new", "rss20.xml", "application/rss+xml");
        serve("/old", () -> new MockResponse.Builder().code(301).addHeader("Location", "/new").build());
        Feed feed = feed(url("/old"), "Umgezogen", null);
        refreshService.refresh(feed.getId());
        assertThat(feedService.get(feed.getId()).getFeedUrl()).isEqualTo(url("/new"));
    }

    @Test
    void refreshesAsynchronouslyInBackground() throws Exception {
        serve("/bg", "rss20.xml", "application/rss+xml");
        Feed feed = feed(url("/bg"), null, null);
        assertThat(refreshService.refreshDueFeeds()).isEqualTo(1);
        long deadline = System.currentTimeMillis() + 10_000;
        while (articleRepository.findIdsByFeed(feed.getId()).isEmpty() && System.currentTimeMillis() < deadline) {
            Thread.sleep(50);
        }
        assertThat(articleRepository.findIdsByFeed(feed.getId())).hasSize(2);
        Thread.sleep(200);
        // Gerade abgerufen: nicht erneut fällig
        assertThat(refreshService.refreshDueFeeds()).isZero();
        refreshService.refreshAllAsync();
        assertThatThrownBy(() -> refreshService.refresh(4711L)).isInstanceOf(ApiException.class);
    }

    @Test
    void backoffDoublesPerErrorUpTo24Hours() {
        Duration base = Duration.ofMinutes(30);
        assertThat(FeedRefreshService.effectiveInterval(base, 0)).isEqualTo(base);
        assertThat(FeedRefreshService.effectiveInterval(base, 1)).isEqualTo(Duration.ofHours(1));
        assertThat(FeedRefreshService.effectiveInterval(base, 3)).isEqualTo(Duration.ofHours(4));
        assertThat(FeedRefreshService.effectiveInterval(base, 50)).isEqualTo(Duration.ofHours(24));

        Feed feed = new Feed("https://x.example.org", Instant.now());
        Instant now = Instant.parse("2026-12-20T12:00:00Z");
        assertThat(FeedRefreshService.isDue(feed, base, now)).isTrue();
        feed.setLastFetchedAt(now.minus(Duration.ofMinutes(40)));
        assertThat(FeedRefreshService.isDue(feed, base, now)).isTrue();
        feed.setErrorCount(1);
        assertThat(FeedRefreshService.isDue(feed, base, now)).isFalse();
    }
}
