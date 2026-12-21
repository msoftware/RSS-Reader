package de.example.reader.ai;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** HTML für die Übersetzung: Struktur bleibt, Links werden zu Platzhaltern, die Antwort wird bereinigt. */
class TranslationHtmlTest {

    private static final String ARTICLE = """
            <div class="intro"><p>Mistral released <strong>two models</strong>.</p>
            <figure><img src="https://img.example/a.png" alt="Chart"></figure>
            <p><img src="https://img.example/b.png"></p>
            <h2 id="specs">Specs</h2>
            <table class="wp-table"><thead><tr><th>Feature</th>
            <th><a href="https://huggingface.co/mistralai/flash" target="_blank" rel="noopener noreferrer">Flash</a></th>
            </tr></thead><tbody><tr><td colspan="2" style="color:red">Total params</td></tr></tbody></table>
            <ul><li>Open weights</li><li>MoE with <code>top_k=8</code></li></ul>
            <pre>pip install   mistral
              --upgrade</pre>
            <script>alert(1)</script></div>""";

    @Test
    void keepsStructureDropsImagesAndAttributesAndReplacesLinks() {
        TranslationHtml.Prepared p = TranslationHtml.prepare(ARTICLE, 10_000);
        assertThat(p.html())
                .contains("<p>Mistral released <strong>two models</strong>.</p>")
                .contains("<h2>Specs</h2>")
                .contains("<table><thead><tr><th>Feature</th> <th><a href=\"#1\">Flash</a></th>")
                .contains("<td colspan=\"2\">Total params</td>")
                .contains("<ul><li>Open weights</li><li>MoE with <code>top_k=8</code></li></ul>")
                .contains("<pre>pip install   mistral\n  --upgrade</pre>")
                .doesNotContain("img", "figure", "class=", "style=", "target=", "script", "alert", "<div");
        assertThat(p.links()).containsExactly("https://huggingface.co/mistralai/flash");
        assertThat(p.truncated()).isFalse();
    }

    @Test
    void cutsOnlyBetweenWholeBlocks() {
        String html = "<p>" + "a".repeat(60) + "</p><p>" + "b".repeat(60) + "</p><p>" + "c".repeat(60) + "</p>";
        TranslationHtml.Prepared p = TranslationHtml.prepare(html, 150);
        assertThat(p.html()).isEqualTo("<p>" + "a".repeat(60) + "</p><p>" + "b".repeat(60) + "</p>");
        assertThat(p.truncated()).isTrue();
    }

    @Test
    void plainTextStaysText() {
        TranslationHtml.Prepared p = TranslationHtml.prepare("Nur ein Satz & mehr.", 1000);
        assertThat(p.html()).isEqualTo("Nur ein Satz &amp; mehr.");
    }

    @Test
    void restoreInsertsKnownLinksAndRemovesEverythingUnsafe() {
        String answer = """
                <h2 onclick="x()">Daten</h2>
                <table><tr><th>Merkmal</th><th><a href="#1">Flash</a></th></tr>
                <tr><td colspan="2" style="x">Parameter</td><td rowspan="abc">x</td></tr></table>
                <p><a href="#7">kaputt</a> <a href="javascript:alert(1)">böse</a> <a href="https://evil.example">fremd</a></p>
                <img src="https://evil.example/t.png" onerror="alert(1)"><script>alert(2)</script>""";
        String html = TranslationHtml.restore(answer, List.of("https://huggingface.co/mistralai/flash"));
        assertThat(html)
                .contains("<h2>Daten</h2>")
                .contains("<a href=\"https://huggingface.co/mistralai/flash\" target=\"_blank\" "
                        + "rel=\"noopener noreferrer\">Flash</a>")
                .contains("<td colspan=\"2\">Parameter</td><td>x</td>")
                .contains("<p>kaputt böse fremd</p>")
                .doesNotContain("onclick", "style", "javascript", "evil", "img", "script", "alert");
    }

    @Test
    void restoreUnwrapsMarkdownFence() {
        assertThat(TranslationHtml.restore("```html\n<p>Hallo</p>\n```", List.of())).isEqualTo("<p>Hallo</p>");
    }

    @Test
    void translationKeepsTitleAsTextAndBodyAsHtml() {
        String text = TranslationService.clean("<h1>Mistral veröffentlicht Modelle</h1>\n\n<ul><li>Offen</li></ul>",
                List.of());
        assertThat(text).isEqualTo("Mistral veröffentlicht Modelle\n\n<ul><li>Offen</li></ul>");
        assertThat(TranslationService.clean("Nur ein Titel", List.of())).isEqualTo("Nur ein Titel");
        assertThat(TranslationService.clean("Titel: Neue Modelle\n\n<p>Text</p>", List.of()))
                .isEqualTo("Neue Modelle\n\n<p>Text</p>");
    }
}
