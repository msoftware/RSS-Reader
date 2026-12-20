package de.example.reader.fetch;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UrlUtilsTest {

    @Test
    void addsHttpsWhenSchemeMissing() throws Exception {
        assertThat(UrlUtils.normalizeUserUrl(" example.org/feed ")).isEqualTo("https://example.org/feed");
        assertThat(UrlUtils.normalizeUserUrl("localhost:8080/rss")).isEqualTo("https://localhost:8080/rss");
    }

    @Test
    void rejectsOtherSchemes() {
        for (String url : new String[]{"file:///etc/passwd", "ftp://example.org/x", "jar:file:x!/y", "mailto:a@b"}) {
            assertThatThrownBy(() -> UrlUtils.normalizeUserUrl(url)).isInstanceOf(FetchException.class);
        }
    }

    @Test
    void resolvesRelativeUrls() {
        assertThat(UrlUtils.resolve("https://a.org/x/y", "../z")).isEqualTo("https://a.org/z");
        assertThat(UrlUtils.resolve(null, "z")).isNull();
        assertThat(UrlUtils.resolve("https://a.org/", "https://b.org/")).isEqualTo("https://b.org/");
        assertThat(UrlUtils.faviconFor("https://a.org/blog/")).isEqualTo("https://a.org/favicon.ico");
        assertThat(UrlUtils.origin("http://a.org:81/blog/")).isEqualTo("http://a.org:81/");
    }
}
