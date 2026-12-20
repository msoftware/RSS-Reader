package de.example.reader.fetch;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class HtmlSanitizerTest {

    private final HtmlSanitizer sanitizer = new HtmlSanitizer();

    @Test
    void removesScriptsEventHandlersAndJavascriptLinks() {
        String html = "<p onclick=\"x()\">Text</p><script>alert(1)</script><a href=\"javascript:alert(1)\">Link</a>";
        String clean = sanitizer.sanitize(html, "https://example.org/a/b");
        assertThat(clean).isEqualTo("<p>Text</p>Link");
    }

    @Test
    void makesRelativeUrlsAbsoluteAndAddsAttributes() {
        String clean = sanitizer.sanitize("<a href=\"x\">x</a><img src=\"/i.png\">", "https://example.org/a/b");
        assertThat(clean).isEqualTo("<a href=\"https://example.org/a/x\" target=\"_blank\" rel=\"noopener noreferrer\">x</a>"
                + "<img src=\"https://example.org/i.png\" loading=\"lazy\">");
    }

    @Test
    void handlesEmptyInput() {
        assertThat(sanitizer.sanitize(null, null)).isNull();
        assertThat(sanitizer.sanitize("   ", null)).isNull();
        assertThat(sanitizer.toPlainText(null)).isEmpty();
        assertThat(sanitizer.firstImage(null)).isNull();
    }

    @Test
    void findsFirstImage() {
        assertThat(sanitizer.firstImage("<p>a</p><img src=\"https://x/1.png\"><img src=\"https://x/2.png\">"))
                .isEqualTo("https://x/1.png");
    }

    @Test
    void truncatesAtWordBoundary() {
        String text = "Wort ".repeat(200);
        String result = TextUtils.truncateAtWord(text, 500);
        assertThat(result).hasSizeLessThanOrEqualTo(500).endsWith("Wort…");
        assertThat(TextUtils.truncateAtWord("kurz", 500)).isEqualTo("kurz");
    }
}
