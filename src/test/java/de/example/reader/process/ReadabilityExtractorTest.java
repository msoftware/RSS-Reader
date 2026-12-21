package de.example.reader.process;

import de.example.reader.support.Fixtures;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReadabilityExtractorTest {

    private static Document page() {
        return Jsoup.parse(Fixtures.text("article-page.html"), "https://blog.example.org/haeuser");
    }

    @Test
    void findsTheMainTextAndDropsNavigationSidebarAndComments() {
        String html = ReadabilityExtractor.extract(page(), null);
        String text = Jsoup.parse(html).text();
        assertThat(text).contains("Schicht für Schicht", "Die Bauindustrie staunt", "Kritiker weisen");
        assertThat(text).doesNotContain("Beliebt", "Toller Artikel", "Impressum", "Archiv", "tracking");
    }

    @Test
    void prefersAnUniqueArticleElement() {
        Document doc = Jsoup.parse("<body><div class=sidebar><p>" + "Seitenleiste ".repeat(30) + "</p></div>"
                + "<article><p>" + "Haupttext ".repeat(30) + "</p><div class=share>Teilen</div></article></body>");
        String html = ReadabilityExtractor.extract(doc, null);
        assertThat(html).startsWith("<article>").contains("Haupttext").doesNotContain("Teilen", "Seitenleiste");
    }

    @Test
    void usesTheContentSelectorWhenGiven() {
        String html = ReadabilityExtractor.extract(page(), ".comments");
        assertThat(Jsoup.parse(html).text()).contains("Toller Artikel").doesNotContain("Bauindustrie");
        assertThat(ReadabilityExtractor.extract(page(), ".gibt-es-nicht")).isNull();
        assertThatThrownBy(() -> ReadabilityExtractor.extract(page(), "div[["))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Ungültiger CSS-Selektor");
    }

    @Test
    void returnsNullWhenThereIsNoRealText() {
        assertThat(ReadabilityExtractor.extract(Jsoup.parse("<body><p>Kurz.</p></body>"), null)).isNull();
        assertThat(ReadabilityExtractor.extract(Jsoup.parse("<body><nav><p>" + "Menü ".repeat(100)
                + "</p></nav></body>"), null)).isNull();
    }
}
