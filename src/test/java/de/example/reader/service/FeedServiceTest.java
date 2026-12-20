package de.example.reader.service;

import de.example.reader.domain.Article;
import de.example.reader.domain.Feed;
import de.example.reader.domain.FeedFolder;
import de.example.reader.domain.SaveFolder;
import de.example.reader.fetch.FeedCandidate;
import de.example.reader.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FeedServiceTest extends IntegrationTest {

    @Autowired
    FeedService feedService;
    @Autowired
    FeedFolderService folderService;
    @Autowired
    ArticleService articleService;
    @Autowired
    SaveFolderService saveFolderService;

    @Test
    void subscribesByFeedUrlAndStoresArticlesImmediately() {
        serve("/rss20.xml", "rss20.xml", "application/rss+xml");
        Feed feed = feedService.subscribe(url("/rss20.xml"), null);
        assertThat(feed.getTitle()).isEqualTo("Technik Blog");
        assertThat(feed.getSiteUrl()).isEqualTo("https://blog.example.org/");
        assertThat(feed.getLastSuccessAt()).isNotNull();
        assertThat(articleRepository.findIdsByFeed(feed.getId())).hasSize(2);
    }

    @Test
    void subscribesAtomFeedIntoFolder() {
        FeedFolder folder = folder("Technik");
        serve("/atom.xml", "atom10.xml", "application/atom+xml");
        Feed feed = feedService.subscribe(url("/atom.xml"), folder.getId());
        assertThat(feedService.get(feed.getId()).getFolderId()).isEqualTo(folder.getId());
        assertThat(articleRepository.findIdsByFeed(feed.getId())).hasSize(2);
    }

    @Test
    void discoversSingleFeedOnWebsite() {
        serve("/site", "page-one-feed.html", "text/html; charset=utf-8");
        serve("/rss.xml", "rss20.xml", "application/rss+xml");
        Feed feed = feedService.subscribe(url("/site"), null);
        assertThat(feed.getFeedUrl()).isEqualTo(url("/rss.xml"));
    }

    @Test
    void offersCandidatesWhenWebsiteHasSeveralFeeds() {
        serve("/two", "page-two-feeds.html", "text/html");
        assertThatThrownBy(() -> feedService.subscribe(url("/two"), null))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    @SuppressWarnings("unchecked")
                    List<FeedCandidate> candidates = (List<FeedCandidate>) e.getProperties().get("candidates");
                    assertThat(candidates).extracting(FeedCandidate::url)
                            .containsExactly(url("/feed.rss"), "https://site.example.org/feed.atom");
                });
        assertThat(feedRepository.count()).isZero();
    }

    @Test
    void rejectsDuplicateSubscription() {
        serve("/rss20.xml", "rss20.xml", "application/rss+xml");
        feedService.subscribe(url("/rss20.xml"), null);
        assertThatThrownBy(() -> feedService.subscribe(url("/rss20.xml"), null))
                .isInstanceOf(ApiException.class).hasMessage("Dieser Feed ist bereits abonniert");
    }

    @Test
    void rejectsDuplicateDiscoveredFeed() {
        serve("/rss.xml", "rss20.xml", "application/rss+xml");
        serve("/site", "page-one-feed.html", "text/html");
        feedService.subscribe(url("/rss.xml"), null);
        assertThatThrownBy(() -> feedService.subscribe(url("/site"), null))
                .isInstanceOf(ApiException.class).hasMessage("Dieser Feed ist bereits abonniert");
    }

    @Test
    void reportsPagesWithoutFeedAndBrokenFeeds() {
        serve("/nofeed", "page-no-feed.html", "text/html");
        serve("/broken", "broken.xml", "application/xml");
        assertThatThrownBy(() -> feedService.subscribe(url("/nofeed"), null))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT));
        assertThatThrownBy(() -> feedService.subscribe(url("/broken"), null))
                .isInstanceOf(ApiException.class).hasMessageStartingWith("Kein gültiger RSS- oder Atom-Feed");
        assertThatThrownBy(() -> feedService.subscribe(url("/missing"), null))
                .isInstanceOf(ApiException.class).hasMessageContaining("404");
        assertThatThrownBy(() -> feedService.subscribe("file:///etc/passwd", null))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
        assertThatThrownBy(() -> feedService.subscribe(url("/x"), 999L))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void renamesAndMovesFeed() {
        FeedFolder folder = folder("News");
        Feed feed = feed("https://a.example.org/rss", "Original", null);
        Article article = article(feed, "Artikel", "Text", Instant.now());

        Map<String, Object> changes = new HashMap<>();
        changes.put("customTitle", "Mein Name");
        changes.put("folderId", folder.getId());
        Feed updated = feedService.update(feed.getId(), changes);
        assertThat(updated.getDisplayTitle()).isEqualTo("Mein Name");
        assertThat(feedService.get(feed.getId()).getFolderId()).isEqualTo(folder.getId());
        assertThat(reload(article.getId()).getFeedTitleSnapshot()).isEqualTo("Mein Name");

        Map<String, Object> reset = new HashMap<>();
        reset.put("customTitle", " ");
        reset.put("folderId", null);
        feedService.update(feed.getId(), reset);
        Feed again = feedService.get(feed.getId());
        assertThat(again.getDisplayTitle()).isEqualTo("Original");
        assertThat(again.getFolderId()).isNull();

        assertThatThrownBy(() -> feedService.update(feed.getId(), Map.of("folderId", "x")))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> feedService.update(feed.getId(), Map.of("customTitle", 5)))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void deletingFeedKeepsStarredAndSavedArticles() {
        Feed feed = feed("https://a.example.org/rss", "Wird abbestellt", null);
        Article plain = article(feed, "Normal", "a", Instant.now());
        Article starred = article(feed, "Mit Stern", "b", Instant.now());
        Article saved = article(feed, "Gespeichert", "c", Instant.now());
        articleService.star(starred.getId(), true);
        SaveFolder folder = saveFolderService.create("Später");
        articleService.setSaveFolders(saved.getId(), List.of(folder.getId()));

        feedService.delete(feed.getId());

        assertThat(feedRepository.existsById(feed.getId())).isFalse();
        assertThat(articleRepository.existsById(plain.getId())).isFalse();
        Article keptStarred = reload(starred.getId());
        assertThat(keptStarred.getFeed()).isNull();
        assertThat(keptStarred.getFeedTitle()).isEqualTo("Wird abbestellt");
        assertThat(reload(saved.getId()).getFeed()).isNull();
        assertThatThrownBy(() -> feedService.delete(feed.getId())).isInstanceOf(ApiException.class);
    }

    @Test
    void folderLifecycle() {
        FeedFolder folder = folderService.create("Technik");
        Feed feed = feed("https://a.example.org/rss", "A", folder);
        assertThatThrownBy(() -> folderService.create("technik")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> folderService.create(" ")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> folderService.create("x".repeat(101))).isInstanceOf(ApiException.class);

        FeedFolder other = folderService.create("Andere");
        assertThatThrownBy(() -> folderService.rename(other.getId(), "Technik")).isInstanceOf(ApiException.class);
        assertThat(folderService.rename(folder.getId(), "IT").getName()).isEqualTo("IT");
        assertThat(folderService.findOrCreate("it").getId()).isEqualTo(folder.getId());

        folderService.reorder(List.of(other.getId(), folder.getId()));
        assertThat(folderService.list()).extracting(FeedFolder::getName).containsExactly("Andere", "IT");
        assertThatThrownBy(() -> folderService.reorder(List.of(12345L))).isInstanceOf(ApiException.class);

        folderService.delete(folder.getId());
        assertThat(feedService.get(feed.getId()).getFolderId()).isNull();
        assertThatThrownBy(() -> folderService.get(folder.getId())).isInstanceOf(ApiException.class);
    }

    @Test
    void reordersFeeds() {
        Feed a = feed("https://a.example.org/rss", "A", null);
        Feed b = feed("https://b.example.org/rss", "B", null);
        feedService.reorder(List.of(b.getId(), a.getId()));
        assertThat(feedService.get(b.getId()).getPosition()).isZero();
        assertThat(feedService.get(a.getId()).getPosition()).isEqualTo(1);
        assertThat(feedService.allIds()).containsExactlyInAnyOrder(a.getId(), b.getId());
        assertThatThrownBy(() -> feedService.reorder(List.of(999L))).isInstanceOf(ApiException.class);
    }
}
