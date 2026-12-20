package de.example.reader.service;

import de.example.reader.domain.Article;
import de.example.reader.domain.Feed;
import de.example.reader.domain.SaveFolder;
import de.example.reader.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class RetentionServiceTest extends IntegrationTest {

    @Autowired
    RetentionService retentionService;
    @Autowired
    ArticleService articleService;
    @Autowired
    SaveFolderService saveFolderService;
    @Autowired
    SettingsService settingsService;
    @Autowired
    FeedService feedService;

    private void makeOld(Article article, int days) {
        Timestamp old = Timestamp.from(Instant.now().minus(Duration.ofDays(days)));
        jdbc.update("update article set published_at = ?, fetched_at = ? where id = ?", old, old, article.getId());
    }

    @Test
    void deletesOnlyOldReadArticlesWithoutStarOrSaveFolder() {
        Feed feed = feed("https://a.example.org/rss", "A", null);
        Article oldRead = article(feed, "alt gelesen", "x", Instant.now());
        Article oldUnread = article(feed, "alt ungelesen", "x", Instant.now());
        Article oldStarred = article(feed, "alt mit Stern", "x", Instant.now());
        Article oldSaved = article(feed, "alt gespeichert", "x", Instant.now());
        Article recentRead = article(feed, "neu gelesen", "x", Instant.now());
        for (Article a : List.of(oldRead, oldUnread, oldStarred, oldSaved)) {
            makeOld(a, 100);
        }
        articleService.markRead(List.of(oldRead.getId(), oldStarred.getId(), oldSaved.getId(), recentRead.getId()), true);
        articleService.star(oldStarred.getId(), true);
        SaveFolder folder = saveFolderService.create("Archiv");
        articleService.setSaveFolders(oldSaved.getId(), List.of(folder.getId()));

        assertThat(retentionService.cleanup(0)).isEqualTo(1);
        assertThat(articleRepository.existsById(oldRead.getId())).isFalse();
        assertThat(articleRepository.findAllById(List.of(oldUnread.getId(), oldStarred.getId(), oldSaved.getId(),
                recentRead.getId()))).hasSize(4);
    }

    @Test
    void keepsNewestArticlesOfEachFeed() {
        Feed feed = feed("https://a.example.org/rss", "A", null);
        Article oldest = article(feed, "ältester", "x", Instant.now());
        Article older = article(feed, "älter", "x", Instant.now());
        Article old = article(feed, "alt", "x", Instant.now());
        makeOld(oldest, 300);
        makeOld(older, 200);
        makeOld(old, 100);
        articleService.markRead(List.of(oldest.getId(), older.getId(), old.getId()), true);

        assertThat(retentionService.cleanup(2)).isEqualTo(1);
        assertThat(articleRepository.existsById(oldest.getId())).isFalse();
        assertThat(articleRepository.findAllById(List.of(older.getId(), old.getId()))).hasSize(2);
        // Mit dem Standard (200 je Abo) bleibt hier alles stehen
        assertThat(retentionService.cleanup()).isZero();
    }

    @Test
    void respectsConfiguredRetentionAndSurvivesUnsubscribe() {
        settingsService.update(Map.of("retentionDays", 10));
        Feed feed = feed("https://a.example.org/rss", "A", null);
        Article starred = article(feed, "Stern", "x", Instant.now());
        Article middle = article(feed, "Mitte", "x", Instant.now());
        makeOld(starred, 400);
        makeOld(middle, 20);
        articleService.markRead(List.of(starred.getId(), middle.getId()), true);
        articleService.star(starred.getId(), true);

        feedService.delete(feed.getId());
        retentionService.scheduledCleanup();

        assertThat(articleRepository.existsById(starred.getId())).isTrue();
        assertThat(articleRepository.existsById(middle.getId())).isFalse();
    }
}
