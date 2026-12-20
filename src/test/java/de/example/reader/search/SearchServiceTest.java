package de.example.reader.search;

import de.example.reader.domain.Article;
import de.example.reader.domain.Feed;
import de.example.reader.domain.FeedFolder;
import de.example.reader.service.ApiException;
import de.example.reader.service.ArticleService;
import de.example.reader.support.IntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SearchServiceTest extends IntegrationTest {

    private static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");

    @Autowired
    SearchService searchService;
    @Autowired
    ArticleService articleService;

    private Feed tech;
    private Feed news;
    private FeedFolder folder;
    private Article haeuser;
    private Article kernel;
    private Article zug;

    @BeforeEach
    void data() {
        folder = folder("Technik");
        tech = feed("https://tech.example.org/rss", "Technik Blog", folder);
        news = feed("https://news.example.org/rss", "Nachrichten", null);
        haeuser = article(tech, "Neue Häuser aus dem Drucker", "Die Bauindustrie staunt über gedruckte Wände", T0);
        kernel = article(tech, "Linux Kernel erschienen", "Der Kernel bringt neue Treiber für Grafikkarten",
                T0.plusSeconds(60));
        zug = article(news, "Zugverkehr", "Wegen Bauarbeiten fallen Züge aus. Kernel spielt keine Rolle.",
                T0.plusSeconds(120));
    }

    private List<Long> ids(String q) {
        return ids(new SearchQuery(q, null, null, false, false, "relevance", 0, 50));
    }

    private List<Long> ids(SearchQuery query) {
        return searchService.search(query).hits().stream().map(h -> h.article().id()).toList();
    }

    @Test
    void findsUmlautsWrittenWithAe() {
        assertThat(ids("Haeuser")).containsExactly(haeuser.getId());
        assertThat(ids("häuser")).containsExactly(haeuser.getId());
        assertThat(ids("Zuege")).containsExactly(zug.getId());
    }

    @Test
    void requiresAllWords() {
        assertThat(ids("Kernel Treiber")).containsExactly(kernel.getId());
        assertThat(ids("Kernel")).containsExactlyInAnyOrder(kernel.getId(), zug.getId());
    }

    @Test
    void ranksTitleHigherThanContent() {
        assertThat(ids("Kernel").getFirst()).isEqualTo(kernel.getId());
    }

    @Test
    void supportsPhrasesAndPrefixes() {
        assertThat(ids("\"neue Treiber\"")).containsExactly(kernel.getId());
        assertThat(ids("\"Treiber neue\"")).isEmpty();
        assertThat(ids("Bauind*")).containsExactly(haeuser.getId());
        assertThat(ids("Grafik*")).containsExactly(kernel.getId());
    }

    @Test
    void searchesAuthorAndFeedName() {
        assertThat(ids("Nachrichten")).containsExactly(zug.getId());
    }

    @Test
    void invalidInputDoesNotFail() {
        assertThat(ids("Kernel AND (( -\" *")).isNotNull();
        assertThat(ids("\"Kernel")).contains(kernel.getId());
        assertThat(ids("((( ))) ***")).isEmpty();
        assertThatThrownBy(() -> ids("  ")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> ids(new SearchQuery("x", null, null, false, false, "wild", 0, 50)))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> ids(new SearchQuery("x", null, null, false, false, "newest", -1, 50)))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> ids("x".repeat(501))).isInstanceOf(ApiException.class);
    }

    @Test
    void highlightsMatchesInTitleAndSummary() {
        SearchResultPage result = searchService.search(new SearchQuery("Kernel", null, null, false, false,
                "relevance", 0, 50));
        SearchHit hit = result.hits().stream().filter(h -> h.article().id().equals(kernel.getId())).findFirst()
                .orElseThrow();
        assertThat(hit.titleHighlight()).isEqualTo("Linux <mark>Kernel</mark> erschienen");
        assertThat(hit.summaryHighlight()).contains("<mark>Kernel</mark>");
        assertThat(result.total()).isEqualTo(2);
    }

    @Test
    void filtersByFeedFolderUnreadAndStar() {
        assertThat(ids(new SearchQuery("Kernel", null, folder.getId(), false, false, "relevance", 0, 50)))
                .containsExactly(kernel.getId());
        assertThat(ids(new SearchQuery("Kernel", news.getId(), null, false, false, "relevance", 0, 50)))
                .containsExactly(zug.getId());
        articleService.markRead(List.of(kernel.getId()), true);
        assertThat(ids(new SearchQuery("Kernel", null, null, true, false, "relevance", 0, 50)))
                .containsExactly(zug.getId());
        articleService.star(zug.getId(), true);
        assertThat(ids(new SearchQuery("Kernel", null, null, false, true, "relevance", 0, 50)))
                .containsExactly(zug.getId());
        FeedFolder empty = folder("Leer");
        assertThat(ids(new SearchQuery("Kernel", null, empty.getId(), false, false, "relevance", 0, 50))).isEmpty();
    }

    @Test
    void sortsByDateAndPaginates() {
        SearchResultPage page = searchService.search(new SearchQuery("Kernel", null, null, false, false, "newest", 0, 1));
        assertThat(page.hits()).extracting(h -> h.article().id()).containsExactly(zug.getId());
        assertThat(page.total()).isEqualTo(2);
        SearchResultPage second = searchService.search(new SearchQuery("Kernel", null, null, false, false, "newest", 1, 1));
        assertThat(second.hits()).extracting(h -> h.article().id()).containsExactly(kernel.getId());
    }

    @Test
    void findsArticlesOfUnsubscribedFeedsByStoredFeedName() {
        articleService.star(haeuser.getId(), true);
        assertThat(ids("Technik")).contains(haeuser.getId());
    }
}
