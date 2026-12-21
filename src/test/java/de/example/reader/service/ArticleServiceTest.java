package de.example.reader.service;

import de.example.reader.domain.Article;
import de.example.reader.domain.Feed;
import de.example.reader.domain.FeedFolder;
import de.example.reader.domain.SaveFolder;
import de.example.reader.repository.ArticleRow;
import de.example.reader.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ArticleServiceTest extends IntegrationTest {

    private static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");

    @Autowired
    ArticleService articleService;
    @Autowired
    SaveFolderService saveFolderService;
    @Autowired
    SubscriptionService subscriptionService;

    private ArticlePage list(Long feedId, Long folderId, boolean unreadOnly, String sort, String cursor, int size) {
        return articleService.list(new ArticleQuery(feedId, folderId, null, false, null, unreadOnly, false, sort, cursor, size));
    }

    @Test
    void paginatesWithStableCursor() {
        Feed feed = feed("https://a.example.org/rss", "A", null);
        Article a1 = article(feed, "eins", "x", T0);
        Article a2 = article(feed, "zwei", "x", T0.plusSeconds(60));
        Article a3 = article(feed, "drei", "x", T0.plusSeconds(60));

        ArticlePage first = list(null, null, false, "newest", null, 2);
        assertThat(first.rows()).extracting(ArticleRow::id).containsExactly(a3.getId(), a2.getId());
        assertThat(first.nextCursor()).isNotNull();

        // Ein neuer Artikel trifft ein: die Paginierung bleibt stabil
        article(feed, "vier", "x", T0.plusSeconds(120));
        ArticlePage second = list(null, null, false, "newest", first.nextCursor(), 2);
        assertThat(second.rows()).extracting(ArticleRow::id).containsExactly(a1.getId());
        assertThat(second.nextCursor()).isNull();

        ArticlePage oldest = list(feed.getId(), null, false, "oldest", null, 50);
        assertThat(oldest.rows().getFirst().id()).isEqualTo(a1.getId());
        assertThat(oldest.rows()).hasSize(4);
        assertThat(oldest.rows().getFirst().feedTitle()).isEqualTo("A");
    }

    @Test
    void validatesParameters() {
        assertThatThrownBy(() -> list(null, null, false, "random", null, 10)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> list(null, null, false, "newest", "kaputt!", 10)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> list(null, null, false, "newest", null, 0)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> articleService.get(999L)).isInstanceOf(ApiException.class);
    }

    @Test
    void filtersUnreadAndFolders() {
        FeedFolder folder = folder("Technik");
        Feed inFolder = feed("https://a.example.org/rss", "A", folder);
        Feed other = feed("https://b.example.org/rss", "B", null);
        Article a = article(inFolder, "a", "x", T0);
        Article b = article(other, "b", "x", T0);
        articleService.markRead(List.of(b.getId()), true);

        assertThat(list(null, null, true, "newest", null, 50).rows()).extracting(ArticleRow::id)
                .containsExactly(a.getId());
        assertThat(list(null, folder.getId(), false, "newest", null, 50).rows()).extracting(ArticleRow::id)
                .containsExactly(a.getId());

        UnreadCounts counts = subscriptionService.counts();
        assertThat(counts.total()).isEqualTo(1);
        assertThat(counts.feeds()).containsEntry(inFolder.getId(), 1L).doesNotContainKey(other.getId());
        assertThat(counts.folders()).containsEntry(folder.getId(), 1L);
    }

    @Test
    void marksReadAndUnread() {
        Feed feed = feed("https://a.example.org/rss", "A", null);
        Article a = article(feed, "a", "x", T0);
        assertThat(articleService.markRead(List.of(a.getId()), true)).isEqualTo(1);
        assertThat(articleService.markRead(List.of(a.getId()), true)).isZero();
        assertThat(reload(a.getId()).getReadAt()).isNotNull();
        assertThat(articleService.markRead(List.of(a.getId()), false)).isEqualTo(1);
        assertThat(reload(a.getId()).isRead()).isFalse();
        assertThat(articleService.markRead(List.of(), true)).isZero();
        assertThatThrownBy(() -> articleService.markRead(LongStream.range(0, 1001).boxed().toList(), true))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void markAllReadRespectsViewAndLoadTime() {
        FeedFolder folder = folder("F");
        Feed f1 = feed("https://a.example.org/rss", "A", folder);
        Feed f2 = feed("https://b.example.org/rss", "B", null);
        Article early = article(f1, "früh", "x", T0);
        Article late = article(f1, "spät", "x", T0);
        Article otherFeed = article(f2, "anders", "x", T0);
        Instant loadTime = Instant.now();
        jdbc.update("update article set fetched_at = ? where id = ?",
                Timestamp.from(loadTime.plusSeconds(60)), late.getId());

        assertThat(articleService.markAllRead(null, folder.getId(), loadTime)).isEqualTo(1);
        assertThat(reload(early.getId()).isRead()).isTrue();
        assertThat(reload(late.getId()).isRead()).isFalse();
        assertThat(reload(otherFeed.getId()).isRead()).isFalse();

        assertThat(articleService.markAllRead(f2.getId(), null, loadTime)).isEqualTo(1);
        assertThat(articleService.markAllRead(null, null, loadTime.plus(Duration.ofMinutes(5)))).isEqualTo(1);
        assertThatThrownBy(() -> articleService.markAllRead(null, null, null)).isInstanceOf(ApiException.class);
    }

    @Test
    void starredListSortedByStarTimeIgnoringReadState() throws Exception {
        Feed feed = feed("https://a.example.org/rss", "A", null);
        Article older = article(feed, "alt", "x", T0);
        Article newer = article(feed, "neu", "x", T0.plusSeconds(3600));
        articleService.star(newer.getId(), true);
        Thread.sleep(5);
        articleService.star(older.getId(), true);
        articleService.markRead(List.of(older.getId(), newer.getId()), true);

        ArticlePage starred = articleService.list(new ArticleQuery(null, null, null, true, null, true, false, "newest", null, 50));
        assertThat(starred.rows()).extracting(ArticleRow::id).containsExactly(older.getId(), newer.getId());
        assertThat(subscriptionService.counts().starred()).isEqualTo(2);

        articleService.star(older.getId(), false);
        assertThat(reload(older.getId()).getStarredAt()).isNull();
    }

    @Test
    void savesArticleInSeveralFolders() throws Exception {
        Feed feed = feed("https://a.example.org/rss", "A", null);
        Article a = article(feed, "a", "x", T0);
        Article b = article(feed, "b", "x", T0.plusSeconds(10));
        SaveFolder later = saveFolderService.create("Später lesen");
        SaveFolder recipes = saveFolderService.create("Rezepte");

        assertThat(articleService.setSaveFolders(a.getId(), List.of(later.getId(), recipes.getId())))
                .containsExactlyInAnyOrder(later.getId(), recipes.getId());
        Thread.sleep(5);
        articleService.setSaveFolders(b.getId(), List.of(later.getId()));

        ArticlePage inLater = articleService.list(
                new ArticleQuery(null, null, later.getId(), false, null, true, false, "newest", null, 50));
        assertThat(inLater.rows()).extracting(ArticleRow::id).containsExactly(b.getId(), a.getId());
        assertThat(inLater.saveFolderIds().get(a.getId())).containsExactlyInAnyOrder(later.getId(), recipes.getId());
        assertThat(saveFolderService.articleCounts()).containsEntry(later.getId(), 2L)
                .containsEntry(recipes.getId(), 1L);

        assertThat(articleService.setSaveFolders(a.getId(), List.of(recipes.getId()))).containsExactly(recipes.getId());
        articleService.removeFromSaveFolder(recipes.getId(), a.getId());
        assertThat(articleService.get(a.getId()).saveFolderIds()).isEmpty();
        assertThatThrownBy(() -> articleService.removeFromSaveFolder(recipes.getId(), a.getId()))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> articleService.setSaveFolders(a.getId(), List.of(999L)))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void saveFolderLifecycle() {
        Feed feed = feed("https://a.example.org/rss", "A", null);
        Article a = article(feed, "a", "x", T0);
        SaveFolder folder = saveFolderService.create("Später");
        assertThatThrownBy(() -> saveFolderService.create("später")).isInstanceOf(ApiException.class);
        SaveFolder other = saveFolderService.create("Anderes");
        assertThatThrownBy(() -> saveFolderService.rename(other.getId(), "Später")).isInstanceOf(ApiException.class);
        assertThat(saveFolderService.rename(folder.getId(), "Lesen").getName()).isEqualTo("Lesen");
        assertThat(saveFolderService.list()).extracting(SaveFolder::getName).containsExactly("Lesen", "Anderes");

        articleService.setSaveFolders(a.getId(), List.of(folder.getId()));
        saveFolderService.delete(folder.getId());
        assertThat(articleRepository.existsById(a.getId())).isTrue();
        assertThat(articleService.get(a.getId()).saveFolderIds()).isEmpty();
        assertThatThrownBy(() -> saveFolderService.get(folder.getId())).isInstanceOf(ApiException.class);
    }
}
