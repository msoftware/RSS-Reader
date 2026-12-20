package de.example.reader.fetch;

import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.RecordedRequest;
import okio.Buffer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.util.unit.DataSize;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HttpFetcherTest {

    private MockWebServer server;
    private HttpFetcher fetcher;

    @BeforeEach
    void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        fetcher = new HttpFetcher(new FetchProperties(Duration.ofSeconds(1), DataSize.ofKilobytes(10), 5,
                "RssReader/1.0", 4, false));
    }

    @AfterEach
    void tearDown() {
        fetcher.close();
        server.close();
    }

    private String url(String path) {
        return server.url(path).toString();
    }

    @Test
    void sendsUserAgentAndReturnsEtag() throws Exception {
        server.enqueue(new MockResponse.Builder().code(200).addHeader("ETag", "\"v1\"")
                .addHeader("Last-Modified", "Tue, 01 Dec 2026 10:00:00 GMT")
                .addHeader("Content-Type", "application/rss+xml").body("<rss/>").build());
        FetchResponse response = fetcher.fetch(url("/feed"));
        assertThat(response.notModified()).isFalse();
        assertThat(new String(response.body())).isEqualTo("<rss/>");
        assertThat(response.etag()).isEqualTo("\"v1\"");
        assertThat(response.contentType()).isEqualTo("application/rss+xml");
        RecordedRequest request = server.takeRequest();
        assertThat(request.getHeaders().get("User-Agent")).isEqualTo("RssReader/1.0");
        assertThat(request.getHeaders().get("If-None-Match")).isNull();
    }

    @Test
    void sendsConditionalHeadersAndHandles304() throws Exception {
        server.enqueue(new MockResponse.Builder().code(304).build());
        FetchResponse response = fetcher.fetch(url("/feed"), "\"v1\"", "Tue, 01 Dec 2026 10:00:00 GMT", null);
        assertThat(response.notModified()).isTrue();
        assertThat(response.body()).isEmpty();
        assertThat(response.etag()).isEqualTo("\"v1\"");
        RecordedRequest request = server.takeRequest();
        assertThat(request.getHeaders().get("If-None-Match")).isEqualTo("\"v1\"");
        assertThat(request.getHeaders().get("If-Modified-Since")).isEqualTo("Tue, 01 Dec 2026 10:00:00 GMT");
    }

    @Test
    void reportsPermanentRedirect() throws Exception {
        server.enqueue(new MockResponse.Builder().code(301).addHeader("Location", "/new-feed").build());
        server.enqueue(new MockResponse.Builder().code(200).body("<rss/>").build());
        FetchResponse response = fetcher.fetch(url("/old-feed"));
        assertThat(response.permanentUrl()).isEqualTo(url("/new-feed"));
        assertThat(response.finalUrl()).isEqualTo(url("/new-feed"));
    }

    @Test
    void temporaryRedirectDoesNotChangeUrl() throws Exception {
        server.enqueue(new MockResponse.Builder().code(302).addHeader("Location", "/tmp").build());
        server.enqueue(new MockResponse.Builder().code(200).body("<rss/>").build());
        FetchResponse response = fetcher.fetch(url("/feed"));
        assertThat(response.permanentUrl()).isNull();
        assertThat(response.finalUrl()).isEqualTo(url("/tmp"));
    }

    @Test
    void stopsAfterFiveRedirects() {
        for (int i = 0; i < 7; i++) {
            server.enqueue(new MockResponse.Builder().code(302).addHeader("Location", "/r" + i).build());
        }
        assertThatThrownBy(() -> fetcher.fetch(url("/start")))
                .isInstanceOf(FetchException.class).hasMessageContaining("Zu viele Weiterleitungen");
    }

    @Test
    void rejectsRedirectToOtherScheme() {
        server.enqueue(new MockResponse.Builder().code(302).addHeader("Location", "file:///etc/passwd").build());
        assertThatThrownBy(() -> fetcher.fetch(url("/start")))
                .isInstanceOf(FetchException.class).hasMessageContaining("http oder https");
    }

    @Test
    void timesOutWhenServerIsSlow() {
        server.enqueue(new MockResponse.Builder().code(200).body("<rss/>").headersDelay(3, TimeUnit.SECONDS).build());
        assertThatThrownBy(() -> fetcher.fetch(url("/slow")))
                .isInstanceOf(FetchException.class).hasMessageContaining("Zeitüberschreitung");
    }

    @Test
    void timesOutWhenBodyIsSlow() {
        server.enqueue(new MockResponse.Builder().code(200).body("<rss>" + "x".repeat(2000) + "</rss>")
                .throttleBody(100, 1, TimeUnit.SECONDS).build());
        assertThatThrownBy(() -> fetcher.fetch(url("/slow-body")))
                .isInstanceOf(FetchException.class).hasMessageContaining("Zeitüberschreitung");
    }

    @Test
    void rejectsTooLargeResponses() {
        Buffer big = new Buffer();
        big.write(new byte[20 * 1024]);
        server.enqueue(new MockResponse.Builder().code(200).body(big).build());
        assertThatThrownBy(() -> fetcher.fetch(url("/big")))
                .isInstanceOf(FetchException.class).hasMessageContaining("größer als");
    }

    @Test
    void rejectsTooLargeResponsesWithoutContentLength() {
        server.enqueue(new MockResponse.Builder().code(200).chunkedBody("y".repeat(20 * 1024), 1024).build());
        assertThatThrownBy(() -> fetcher.fetch(url("/big-chunked")))
                .isInstanceOf(FetchException.class).hasMessageContaining("größer als");
    }

    @Test
    void reportsHttpErrors() {
        server.enqueue(new MockResponse.Builder().code(404).build());
        assertThatThrownBy(() -> fetcher.fetch(url("/missing")))
                .isInstanceOf(FetchException.class).hasMessage("HTTP-Fehler 404 (nicht gefunden)");
    }

    @Test
    void rejectsNonHttpUrls() {
        assertThatThrownBy(() -> fetcher.fetch("file:///etc/passwd")).isInstanceOf(FetchException.class);
        assertThatThrownBy(() -> fetcher.fetch("jar:file:/x.jar!/a")).isInstanceOf(FetchException.class);
    }
}
