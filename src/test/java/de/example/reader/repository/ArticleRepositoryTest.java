package de.example.reader.repository;

import de.example.reader.domain.Article;
import de.example.reader.domain.Feed;
import de.example.reader.domain.SaveFolder;
import de.example.reader.domain.SavedArticle;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class ArticleRepositoryTest {

    private static final Instant NOW = Instant.parse("2026-12-20T12:00:00Z");

    @Autowired
    ArticleRepository articles;
    @Autowired
    FeedRepository feeds;
    @Autowired
    SaveFolderRepository saveFolders;
    @Autowired
    SavedArticleRepository savedArticles;

    private Feed feed(String url) {
        Feed feed = new Feed(url, NOW);
        feed.setTitle("Feed");
        return feeds.saveAndFlush(feed);
    }

    private Article article(Feed feed, String guidHash, Instant time) {
        Article article = new Article(feed, guidHash, guidHash, time, time);
        article.setTitle(guidHash);
        return articles.saveAndFlush(article);
    }

    @Test
    void rejectsDuplicateGuidWithinFeedButAllowsAcrossFeeds() {
        Feed a = feed("https://a.example.org/rss");
        Feed b = feed("https://b.example.org/rss");
        article(a, "x".repeat(64), NOW);
        article(b, "x".repeat(64), NOW);
        assertThat(articles.findByFeedAndGuidHashes(a.getId(), List.of("x".repeat(64)))).hasSize(1);
        assertThatThrownBy(() -> article(a, "x".repeat(64), NOW)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void findsExpiredAndDeletableArticles() {
        Feed feed = feed("https://a.example.org/rss");
        Instant old = NOW.minus(Duration.ofDays(100));
        Article oldRead = article(feed, "a".repeat(64), old);
        Article oldStarred = article(feed, "b".repeat(64), old);
        Article oldSaved = article(feed, "c".repeat(64), old);
        Article oldUnread = article(feed, "d".repeat(64), old);
        oldRead.markRead(true, NOW);
        oldStarred.markRead(true, NOW);
        oldStarred.star(true, NOW);
        oldSaved.markRead(true, NOW);
        SaveFolder folder = saveFolders.saveAndFlush(new SaveFolder("Archiv", 0, NOW));
        savedArticles.saveAndFlush(new SavedArticle(folder, oldSaved, NOW));
        articles.flush();

        assertThat(articles.findExpiredIds(NOW.minus(Duration.ofDays(90)), 0)).containsExactly(oldRead.getId());
        // Die neuesten Artikel je Abo bleiben erhalten
        assertThat(articles.findExpiredIds(NOW.minus(Duration.ofDays(90)), 4)).isEmpty();
        assertThat(articles.findDeletableIdsOfFeed(feed.getId()))
                .containsExactlyInAnyOrder(oldRead.getId(), oldUnread.getId());
        assertThat(articles.findKeptArticlesOfFeed(feed.getId())).extracting(Article::getId)
                .containsExactlyInAnyOrder(oldStarred.getId(), oldSaved.getId());
    }
}
