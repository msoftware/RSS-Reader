package de.example.reader.process;

import de.example.reader.fetch.FetchResponse;
import de.example.reader.fetch.HtmlSanitizer;
import de.example.reader.fetch.ParsedEntry;
import de.example.reader.support.Fixtures;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WebFeedParserTest {

    private static final Instant NOW = Instant.parse("2026-12-20T12:00:00Z");
    private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");
    private static final String PAGE = "https://stadtwerke.example.invalid/aktuelles/";
    static final ScraperConfig CONFIG = new ScraperConfig("article.teaser", "h2", "a.more",
            "time, .datum", "dd.MM.yyyy", "p.lead", "img");

    private final WebFeedParser parser = new WebFeedParser(new HtmlSanitizer());

    private static FetchResponse response() {
        return new FetchResponse(false, Fixtures.bytes("web-news.html"), "text/html; charset=utf-8", null, null,
                PAGE, null);
    }

    @Test
    void buildsEntriesFromSelectors() {
        WebFeedParser.Result result = parser.parse(response(), CONFIG, NOW, BERLIN);
        assertThat(result.feed().title()).isEqualTo("Stadtwerke – Aktuelles");
        assertThat(result.feed().siteUrl()).isEqualTo(PAGE);
        assertThat(result.items()).hasSize(4);
        assertThat(result.feed().entries()).hasSize(3);

        ParsedEntry first = result.feed().entries().getFirst();
        assertThat(first.title()).isEqualTo("Neue Ladesäulen am Markt");
        assertThat(first.link()).isEqualTo("https://stadtwerke.example.invalid/aktuelles/ladesaeulen");
        assertThat(first.guid()).isEqualTo(first.link());
        assertThat(first.publishedAt()).isEqualTo(Instant.parse("2026-12-14T08:30:00Z"));
        assertThat(first.imageUrl()).isEqualTo("https://stadtwerke.example.invalid/bilder/ladesaeule.jpg");
        assertThat(first.summary()).isEqualTo("Ab sofort gibt es vier weitere Ladepunkte.");
        assertThat(first.content()).contains("<img src=\"https://stadtwerke.example.invalid/bilder/ladesaeule.jpg\"")
                .contains("<p>Ab sofort gibt es vier weitere Ladepunkte.</p>");

        ParsedEntry second = result.feed().entries().get(1);
        // relativer Link, deutsches Datumsformat in Ortszeit
        assertThat(second.link()).isEqualTo("https://stadtwerke.example.invalid/aktuelles/aktuelles/wasserzaehler?x=1&y=2");
        assertThat(second.publishedAt()).isEqualTo(Instant.parse("2026-12-02T23:00:00Z"));
        assertThat(second.imageUrl()).isNull();

        // ohne Datum gilt der Abrufzeitpunkt
        assertThat(result.feed().entries().get(2).publishedAt()).isEqualTo(NOW);
        assertThat(result.items().get(3).dateFound()).isFalse();
    }

    @Test
    void marksEntriesWithMissingRequiredFields() {
        WebFeedParser.Result result = parser.parse(response(), CONFIG, NOW, BERLIN);
        WebFeedParser.PreviewItem withoutLink = result.items().get(2);
        assertThat(withoutLink.title()).isEqualTo("Ohne Link");
        assertThat(withoutLink.missing()).containsExactly("Link");
        assertThat(result.items()).extracting(WebFeedParser.PreviewItem::title).doesNotContain("Per JavaScript");
    }

    @Test
    void rejectsInvalidConfigurations() {
        assertThatThrownBy(() -> WebFeedParser.validate(null)).hasMessageContaining("Selektoren");
        assertThatThrownBy(() -> WebFeedParser.validate(new ScraperConfig("li", " ", "a", null, null, null, null)))
                .hasMessageContaining("„Titel“");
        assertThatThrownBy(() -> WebFeedParser.validate(new ScraperConfig("li", "h2", "a[[", null, null, null, null)))
                .hasMessageContaining("Ungültiger CSS-Selektor");
        assertThatThrownBy(() -> WebFeedParser.validate(new ScraperConfig("li", "h2", "a", "time", "dd.MM.yyyy{",
                null, null))).hasMessageContaining("Datumsformat");
    }

    @Test
    void readsDatesWithoutAFormat() {
        ScraperConfig noFormat = new ScraperConfig("article.teaser", "h2", "a.more", "time, .datum", null, null, null);
        WebFeedParser.Result result = parser.parse(response(), noFormat, NOW, BERLIN);
        assertThat(result.feed().entries().get(0).publishedAt()).isEqualTo(Instant.parse("2026-12-14T08:30:00Z"));
        assertThat(result.feed().entries().get(1).publishedAt()).isEqualTo(Instant.parse("2026-12-02T23:00:00Z"));
    }
}
