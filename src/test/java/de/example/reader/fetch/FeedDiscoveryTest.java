package de.example.reader.fetch;

import de.example.reader.support.Fixtures;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class FeedDiscoveryTest {

    private final FeedDiscovery discovery = new FeedDiscovery();

    private FetchResponse html(String fixture) {
        return new FetchResponse(false, Fixtures.bytes(fixture), "text/html; charset=utf-8", null, null,
                "https://site.example.org/blog/", null);
    }

    @Test
    void findsAllFeedLinks() {
        var candidates = discovery.discover(html("page-two-feeds.html"));
        assertThat(candidates).extracting(FeedCandidate::url)
                .containsExactly("https://site.example.org/feed.rss", "https://site.example.org/feed.atom");
        assertThat(candidates).extracting(FeedCandidate::type).containsExactly("rss", "atom");
    }

    @Test
    void detectsHtml() {
        assertThat(discovery.looksLikeHtml(html("page-one-feed.html"))).isTrue();
        FetchResponse xml = new FetchResponse(false, Fixtures.bytes("rss20.xml"), "application/xml", null, null, "x", null);
        assertThat(discovery.looksLikeHtml(xml)).isFalse();
        FetchResponse unknown = new FetchResponse(false, Fixtures.bytes("page-no-feed.html"), null, null, null, "x", null);
        assertThat(discovery.looksLikeHtml(unknown)).isTrue();
    }

    @Test
    void returnsEmptyListWithoutFeeds() {
        assertThat(discovery.discover(html("page-no-feed.html"))).isEmpty();
    }

    /** Ohne Zeichensatz im Content-Type gilt die Angabe im HTML, sonst werden Umlaute im Titel zerstört. */
    @Test
    void readsCharsetFromMetaTag() {
        String page = "<html><head><meta charset=\"iso-8859-1\"><link rel=\"alternate\" type=\"application/rss+xml\" "
                + "title=\"Müllers Blog\" href=\"/feed\"></head></html>";
        FetchResponse response = new FetchResponse(false, page.getBytes(StandardCharsets.ISO_8859_1), "text/html", null,
                null, "https://site.example.org/", null);
        assertThat(discovery.discover(response)).extracting(FeedCandidate::title).containsExactly("Müllers Blog");
    }
}
