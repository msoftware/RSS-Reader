package de.example.reader.process;

import de.example.reader.fetch.FetchResponse;
import de.example.reader.fetch.HtmlSanitizer;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class PageExtractorTest {

    @Test
    void removesOnlyTheHeadingThatRepeatsTheTitle() {
        assertThat(PageExtractor.withoutTitleHeading("<h1>Der  Titel</h1><p>Text</p>", "der Titel"))
                .isEqualTo("<p>Text</p>");
        assertThat(PageExtractor.withoutTitleHeading("<h2>Abschnitt</h2><p>Text</p>", "Der Titel"))
                .isEqualTo("<h2>Abschnitt</h2><p>Text</p>");
        assertThat(PageExtractor.withoutTitleHeading(null, "Titel")).isNull();
        assertThat(PageExtractor.withoutTitleHeading("<p>Text</p>", null)).isEqualTo("<p>Text</p>");
    }

    @Test
    void prefersTheDateOfTheArticleOverOtherDatesOnThePage() {
        HtmlSanitizer sanitizer = new HtmlSanitizer();
        PageExtractor extractor = new PageExtractor(sanitizer, new ContentProcessor(sanitizer));
        String header = "<header><time datetime=\"2026-12-31T08:00:00Z\">Heute</time></header>";
        assertThat(published(extractor, header + "<article><time datetime=\"2026-11-02T10:00:00Z\">2.11.</time><p>Text</p></article>"))
                .isEqualTo(Instant.parse("2026-11-02T10:00:00Z"));
        // Ein unlesbares Datum im Artikel verdeckt kein lesbares
        assertThat(published(extractor, "<article><time datetime=\"gestern\">x</time>"
                + "<time datetime=\"2026-11-03T10:00:00Z\">3.11.</time><p>Text</p></article>"))
                .isEqualTo(Instant.parse("2026-11-03T10:00:00Z"));
        assertThat(published(extractor, header + "<p>Text</p>")).isEqualTo(Instant.parse("2026-12-31T08:00:00Z"));
    }

    @Test
    void ignoresRelativeProfileLinksAsAuthor() {
        HtmlSanitizer sanitizer = new HtmlSanitizer();
        PageExtractor extractor = new PageExtractor(sanitizer, new ContentProcessor(sanitizer));
        assertThat(extractor.extract(page("<meta property=\"article:author\" content=\"/autor/jane\"><p>Text</p>"),
                ZoneOffset.UTC).author()).isNull();
        assertThat(extractor.extract(page("<meta name=\"author\" content=\"Jane Doe\"><p>Text</p>"),
                ZoneOffset.UTC).author()).isEqualTo("Jane Doe");
    }

    private static Instant published(PageExtractor extractor, String body) {
        return extractor.extract(page(body), ZoneOffset.UTC).publishedAt();
    }

    private static FetchResponse page(String body) {
        return new FetchResponse(false, ("<html>" + body + "</html>").getBytes(StandardCharsets.UTF_8),
                "text/html; charset=utf-8", null, null, "https://site.example.org/a", null);
    }
}
