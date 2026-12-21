package de.example.reader.process;

import de.example.reader.fetch.HtmlSanitizer;
import de.example.reader.process.RewriteRule.Target;
import de.example.reader.process.RewriteRule.Type;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ContentProcessorTest {

    private final ContentProcessor processor = new ContentProcessor(new HtmlSanitizer());
    private static final String CONTENT = "<p>Text <span class=\"ad\">Werbung</span></p>"
            + "<div class=\"newsletter-box\">Newsletter</div><p>[Anzeige] Mehr Text</p>";

    private static FeedProcessing with(List<String> remove, RewriteRule... rules) {
        return new FeedProcessing(false, null, remove, List.of(rules), null);
    }

    @Test
    void withoutSettingsOnlyComputesSummaryAndReadingTime() {
        ContentProcessor.Result result = processor.process(FeedProcessing.NONE, "Titel", CONTENT, null, null,
                "https://example.org/a");
        assertThat(result.title()).isEqualTo("Titel");
        assertThat(result.content()).isEqualTo(CONTENT);
        assertThat(result.summary()).isEqualTo("Text Werbung Newsletter [Anzeige] Mehr Text");
        assertThat(result.readingTimeMinutes()).isEqualTo(1);
        assertThat(FeedProcessing.NONE.changesContent()).isFalse();
    }

    @Test
    void removesSelectorsAndAppliesRewriteRulesInOrder() {
        ContentProcessor.Result result = processor.process(with(List.of(".ad, .newsletter-box"),
                        new RewriteRule(Type.REPLACE, null, Target.CONTENT, "\\[Anzeige\\] ?", ""),
                        new RewriteRule(Type.REPLACE, null, Target.TITLE, "^\\+\\+ (.*) \\+\\+$", "$1"),
                        // läuft nach der Ersetzung: findet „Mehr“ nur noch ohne Präfix
                        new RewriteRule(Type.REPLACE, null, Target.CONTENT, "<p>Mehr", "<p>Noch mehr"),
                        new RewriteRule(Type.REMOVE, "span", null, null, null)),
                "++ Eilmeldung ++", CONTENT, null, null, "https://example.org/a");
        assertThat(result.title()).isEqualTo("Eilmeldung");
        assertThat(result.content()).isEqualTo("<p>Text </p><p>Noch mehr Text</p>");
        assertThat(result.summary()).isEqualTo("Text Noch mehr Text");
    }

    @Test
    void insertsTheImageOnTopOnlyWhenItIsMissing() {
        RewriteRule insert = new RewriteRule(Type.INSERT_IMAGE, null, null, null, null);
        ContentProcessor.Result result = processor.process(with(List.of(), insert), "T", "<p>Text</p>", null,
                "https://example.org/bild.jpg", "https://example.org/a");
        assertThat(result.content()).startsWith("<p><img src=\"https://example.org/bild.jpg\"")
                .endsWith("<p>Text</p>");

        String withImage = "<p><img src=\"https://example.org/bild.jpg\"></p>";
        assertThat(processor.process(with(List.of(), insert), "T", withImage, null, "https://example.org/bild.jpg",
                null).content()).containsOnlyOnce("bild.jpg");
        assertThat(processor.process(with(List.of(), insert), "T", "<p>Text</p>", null, null, null).content())
                .isEqualTo("<p>Text</p>");
    }

    @Test
    void usesTheFullTextWhenLoadedAndSanitizesTheResult() {
        FeedProcessing fullText = new FeedProcessing(true, null, List.of(), List.of(), null);
        ContentProcessor.Result result = processor.process(fullText, "T", "<p>Anriss</p>",
                "<p>" + "Volltext ".repeat(250) + "</p>", null, null);
        assertThat(result.content()).contains("Volltext").doesNotContain("Anriss");
        assertThat(result.readingTimeMinutes()).isEqualTo(2);
        assertThat(processor.process(fullText, "T", "<p>Anriss</p>", null, null, null).content())
                .isEqualTo("<p>Anriss</p>");

        ContentProcessor.Result evil = processor.process(with(List.of(),
                        new RewriteRule(Type.REPLACE, null, Target.CONTENT, "Text", "<script>alert(1)</script>")),
                "T", "<p>Text</p>", null, null, null);
        assertThat(evil.content()).doesNotContain("script");
    }

    @Test
    void skipsBrokenRulesInsteadOfFailing() {
        ContentProcessor.Result result = processor.process(with(List.of("div[["),
                        new RewriteRule(Type.REPLACE, null, Target.TITLE, "(", "x")),
                "Titel", "<p>Text</p>", null, null, null);
        assertThat(result.title()).isEqualTo("Titel");
        assertThat(result.content()).isEqualTo("<p>Text</p>");
    }
}
