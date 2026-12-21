package de.example.reader.fetch;

import de.example.reader.support.Fixtures;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FeedParserTest {

    private static final Instant NOW = Instant.parse("2026-12-20T12:00:00Z");
    private final FeedParser parser = new FeedParser(new HtmlSanitizer());

    private ParsedFeed parse(String fixture, String contentType, String url) throws FetchException {
        return parser.parse(Fixtures.bytes(fixture), contentType, url, NOW);
    }

    @Test
    void parsesRss091WithoutGuidUsingLinkAsGuid() throws Exception {
        ParsedFeed feed = parse("rss091.xml", "application/rss+xml", "https://old.example.org/rss");
        assertThat(feed.title()).isEqualTo("Alte Nachrichten");
        assertThat(feed.siteUrl()).isEqualTo("https://old.example.org/");
        assertThat(feed.entries()).hasSize(2);
        ParsedEntry first = feed.entries().getFirst();
        assertThat(first.guid()).isEqualTo("https://old.example.org/1");
        assertThat(first.publishedAt()).isEqualTo(NOW);
        assertThat(first.summary()).isEqualTo("Text des ersten Eintrags");
    }

    @Test
    void parsesRss10() throws Exception {
        ParsedFeed feed = parse("rss10.rdf", null, "https://rdf.example.org/rss");
        assertThat(feed.title()).isEqualTo("RDF Feed");
        ParsedEntry entry = feed.entries().getFirst();
        assertThat(entry.title()).isEqualTo("RDF Artikel");
        assertThat(entry.author()).isEqualTo("Erika Mustermann");
        assertThat(entry.publishedAt()).isEqualTo(Instant.parse("2026-12-01T10:00:00Z"));
        assertThat(entry.link()).isEqualTo("https://rdf.example.org/a");
    }

    @Test
    void parsesRss20WithContentImagesAndMedia() throws Exception {
        ParsedFeed feed = parse("rss20.xml", "application/rss+xml; charset=utf-8", "https://blog.example.org/feed");
        assertThat(feed.title()).isEqualTo("Technik Blog");
        assertThat(feed.faviconUrl()).isEqualTo("https://blog.example.org/favicon.ico");
        ParsedEntry haus = feed.entries().get(0);
        assertThat(haus.guid()).isEqualTo("blog-1");
        assertThat(haus.author()).isEqualTo("Max Muster");
        assertThat(haus.categories()).containsExactly("Bauen", "3D-Druck");
        assertThat(haus.publishedAt()).isEqualTo(Instant.parse("2026-12-01T10:00:00Z"));
        assertThat(haus.content()).contains("<b>Häuser</b>").contains("https://blog.example.org/img/haus.jpg");
        assertThat(haus.summary()).isEqualTo("Ganze Häuser entstehen im Drucker. Die Bauindustrie staunt.");
        assertThat(haus.imageUrl()).isEqualTo("https://blog.example.org/img/titel.jpg");

        ParsedEntry kernel = feed.entries().get(1);
        assertThat(kernel.imageUrl()).isEqualTo("https://blog.example.org/img/kernel-thumb.png");
        assertThat(kernel.content()).contains("<i>Kernel</i>");
    }

    @Test
    void parsesAtom10() throws Exception {
        ParsedFeed feed = parse("atom10.xml", "application/atom+xml", "https://atom.example.org/feed.atom");
        assertThat(feed.title()).isEqualTo("Atom Beispiel");
        assertThat(feed.siteUrl()).isEqualTo("https://atom.example.org/");
        ParsedEntry first = feed.entries().get(0);
        assertThat(first.guid()).isEqualTo("urn:uuid:1225c695-cfb8-4ebb-aaaa-80da344efa6a");
        assertThat(first.title()).isEqualTo("Atom <Eintrag> eins");
        assertThat(first.author()).isEqualTo("Anna Autorin");
        assertThat(first.content()).contains("href=\"https://atom.example.org/mehr\"");
        ParsedEntry second = feed.entries().get(1);
        assertThat(second.publishedAt()).isEqualTo(Instant.parse("2026-12-01T08:00:00Z"));
        assertThat(second.content()).contains("&lt;b&gt;spitzen Klammern&lt;/b&gt;").contains("<br>");
    }

    @Test
    void missingDateFallsBackToFetchTime() throws Exception {
        ParsedFeed feed = parse("no-date.xml", null, "https://nodate.example.org/rss");
        assertThat(feed.entries().getFirst().publishedAt()).isEqualTo(NOW);
    }

    @Test
    void missingGuidUsesLinkOrHashOfTitleAndDate() throws Exception {
        ParsedFeed feed = parse("no-guid.xml", null, "https://noguid.example.org/rss");
        assertThat(feed.entries().get(0).guid()).isEqualTo("https://noguid.example.org/mit-link");
        String expected = TextUtils.sha256("Ganz ohne|" + Instant.parse("2026-12-01T11:00:00Z"));
        assertThat(feed.entries().get(1).guid()).isEqualTo(expected);
        assertThat(feed.entries().get(1).link()).isNull();
    }

    @Test
    void readsIso88591FromXmlDeclaration() throws Exception {
        ParsedFeed feed = parse("latin1.xml", "text/xml", "https://latin.example.org/rss");
        assertThat(feed.title()).isEqualTo("Grüße aus Köln");
        assertThat(feed.entries().getFirst().title()).isEqualTo("Schöne Überraschung für Bäcker");
        assertThat(feed.entries().getFirst().summary()).isEqualTo("Straße, Größe, Übermut");
    }

    @Test
    void rejectsBrokenFeed() {
        assertThatThrownBy(() -> parse("broken.xml", null, "https://broken.example.org/rss"))
                .isInstanceOf(FetchException.class)
                .hasMessageStartingWith("Kein gültiger RSS- oder Atom-Feed");
    }

    @Test
    void rejectsDoctypeToPreventXxe() {
        assertThatThrownBy(() -> parse("xxe.xml", null, "https://xxe.example.org/rss"))
                .isInstanceOf(FetchException.class);
    }

    @Test
    void sanitizesDangerousHtml() throws Exception {
        ParsedEntry entry = parse("dirty.xml", null, "https://dirty.example.org/rss").entries().getFirst();
        assertThat(entry.content())
                .doesNotContain("<script", "alert", "<style", "<iframe", "<object", "<form", "<input", "onclick",
                        "onerror", "javascript:")
                .contains("href=\"https://dirty.example.org/andere\"")
                .contains("src=\"https://dirty.example.org/posts/bilder/foto.png\"")
                .contains("target=\"_blank\"")
                .contains("rel=\"noopener noreferrer\"")
                .contains("loading=\"lazy\"");
    }

    @Test
    void plainConvertsMarkupAndEntities() {
        assertThat(FeedParser.plain("Tom &amp; Jerry <b>live</b>")).isEqualTo("Tom & Jerry live");
        assertThat(FeedParser.plain("   ")).isNull();
    }

    @Test
    void detectsVideosAndTheirDuration() throws Exception {
        ParsedFeed feed = parse("video.xml", "application/rss+xml", "https://videos.example.org/feed");
        assertThat(feed.entries()).extracting(ParsedEntry::videoDurationSeconds)
                .containsExactly(754, 3723, 0, null);
        assertThat(parse("rss20.xml", null, "https://blog.example.org/feed").entries())
                .extracting(ParsedEntry::videoDurationSeconds).containsOnlyNulls();
    }

    @Test
    void youTubeChannelPlaylistUsesChannelNameAndPageAndMediaDescription() throws Exception {
        ParsedFeed feed = parse("youtube-uulf.xml", "application/atom+xml",
                "https://www.youtube.com/feeds/videos.xml?playlist_id=UULFsXVk37bltHxD1rDPwtNM8Q");
        assertThat(feed.title()).isEqualTo("Kurzgesagt – In a Nutshell");
        assertThat(feed.siteUrl()).isEqualTo("https://www.youtube.com/channel/UCsXVk37bltHxD1rDPwtNM8Q");
        ParsedEntry entry = feed.entries().getFirst();
        assertThat(entry.link()).isEqualTo("https://www.youtube.com/watch?v=h_eoe--f5Jk");
        assertThat(entry.content()).contains("Sources &amp; further reading").contains("<br>")
                .contains("worst diseases");
        assertThat(entry.imageUrl()).isEqualTo("https://i1.ytimg.com/vi/h_eoe--f5Jk/hqdefault.jpg");
        assertThat(entry.videoDurationSeconds()).isZero();
    }
}
