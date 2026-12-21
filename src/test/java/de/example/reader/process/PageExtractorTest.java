package de.example.reader.process;

import org.junit.jupiter.api.Test;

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
}
