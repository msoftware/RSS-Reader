package de.example.reader.fetch;

import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Ruft Feeds und Webseiten per {@link HttpClient} ab (FA-2.2, FA-2.3): bedingte Anfragen,
 * Timeout, Größenlimit, begrenzte Weiterleitungen und eigener User-Agent.
 */
@Component
public class HttpFetcher implements AutoCloseable {

    private static final String ACCEPT = "application/rss+xml, application/atom+xml, application/rdf+xml;q=0.9, "
            + "application/xml;q=0.9, text/xml;q=0.9, text/html;q=0.8, */*;q=0.5";

    private final FetchProperties properties;
    private final HttpClient client;
    private final ScheduledExecutorService watchdog = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "fetch-watchdog");
        t.setDaemon(true);
        return t;
    });

    public HttpFetcher(FetchProperties properties) {
        this.properties = properties;
        this.client = HttpClient.newBuilder()
                .connectTimeout(properties.timeout())
                .followRedirects(HttpClient.Redirect.NEVER)
                .version(HttpClient.Version.HTTP_1_1)
                .build();
    }

    public FetchResponse fetch(String url) throws FetchException {
        return fetch(url, null, null, null);
    }

    /**
     * Ruft eine URL ab.
     *
     * @param etag         ETag des letzten Abrufs für {@code If-None-Match}
     * @param lastModified Last-Modified des letzten Abrufs für {@code If-Modified-Since}
     * @param userAgent    eigener User-Agent oder {@code null} für den Standard
     */
    public FetchResponse fetch(String url, String etag, String lastModified, String userAgent) throws FetchException {
        URI uri = UrlUtils.toHttpUri(url);
        String permanentUrl = null;
        boolean onlyPermanentRedirects = true;
        long deadline = System.nanoTime() + properties.timeout().toNanos();

        for (int redirects = 0; ; redirects++) {
            HttpRequest.Builder builder = HttpRequest.newBuilder(uri)
                    .timeout(remaining(deadline))
                    .header("User-Agent", userAgent == null || userAgent.isBlank() ? properties.userAgent() : userAgent)
                    .header("Accept", ACCEPT)
                    .GET();
            if (etag != null && !etag.isBlank()) {
                builder.header("If-None-Match", etag);
            }
            if (lastModified != null && !lastModified.isBlank()) {
                builder.header("If-Modified-Since", lastModified);
            }

            HttpResponse<InputStream> response = send(builder.build());
            int status = response.statusCode();

            if (isRedirect(status)) {
                closeQuietly(response.body());
                String location = response.headers().firstValue("Location").orElse(null);
                if (location == null) {
                    throw new FetchException("Weiterleitung ohne Ziel (HTTP " + status + ")");
                }
                if (redirects >= properties.maxRedirects()) {
                    throw new FetchException("Zu viele Weiterleitungen (mehr als " + properties.maxRedirects() + ")");
                }
                URI target = UrlUtils.requireHttp(uri.resolve(location.strip().replace(" ", "%20")));
                if ((status == 301 || status == 308) && onlyPermanentRedirects) {
                    permanentUrl = target.toString();
                } else {
                    onlyPermanentRedirects = false;
                }
                uri = target;
                continue;
            }

            String newEtag = response.headers().firstValue("ETag").orElse(null);
            String newLastModified = response.headers().firstValue("Last-Modified").orElse(null);
            if (status == 304) {
                closeQuietly(response.body());
                return new FetchResponse(true, new byte[0], null, newEtag != null ? newEtag : etag,
                        newLastModified != null ? newLastModified : lastModified, uri.toString(), permanentUrl);
            }
            if (status < 200 || status >= 300) {
                closeQuietly(response.body());
                throw new FetchException("HTTP-Fehler " + status + describeStatus(status));
            }

            long contentLength = response.headers().firstValueAsLong("Content-Length").orElse(-1);
            if (contentLength > properties.maxSize().toBytes()) {
                closeQuietly(response.body());
                throw tooLarge();
            }
            byte[] body = readLimited(response.body(), deadline);
            String contentType = response.headers().firstValue("Content-Type").orElse(null);
            return new FetchResponse(false, body, contentType, newEtag, newLastModified, uri.toString(), permanentUrl);
        }
    }

    private HttpResponse<InputStream> send(HttpRequest request) throws FetchException {
        try {
            return client.send(request, HttpResponse.BodyHandlers.ofInputStream());
        } catch (HttpTimeoutException e) {
            throw new FetchException("Zeitüberschreitung nach " + properties.timeout().toSeconds() + " s", e);
        } catch (IOException e) {
            String reason = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            throw new FetchException("Verbindung fehlgeschlagen: " + reason, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new FetchException("Abruf abgebrochen", e);
        }
    }

    private byte[] readLimited(InputStream in, long deadline) throws FetchException {
        long max = properties.maxSize().toBytes();
        AtomicBoolean timedOut = new AtomicBoolean();
        ScheduledFuture<?> guard = watchdog.schedule(() -> {
            timedOut.set(true);
            closeQuietly(in);
        }, Math.max(1, remaining(deadline).toMillis()), TimeUnit.MILLISECONDS);
        try (in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[16 * 1024];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
                if (out.size() > max) {
                    throw tooLarge();
                }
            }
            return out.toByteArray();
        } catch (IOException e) {
            if (timedOut.get()) {
                throw new FetchException("Zeitüberschreitung nach " + properties.timeout().toSeconds() + " s", e);
            }
            throw new FetchException("Lesen der Antwort fehlgeschlagen: " + e.getMessage(), e);
        } finally {
            guard.cancel(false);
        }
    }

    private FetchException tooLarge() {
        return new FetchException("Antwort größer als " + properties.maxSize().toMegabytes() + " MB");
    }

    private static Duration remaining(long deadline) {
        long nanos = deadline - System.nanoTime();
        return Duration.ofNanos(Math.max(nanos, TimeUnit.MILLISECONDS.toNanos(1)));
    }

    private static boolean isRedirect(int status) {
        return status == 301 || status == 302 || status == 303 || status == 307 || status == 308;
    }

    private static String describeStatus(int status) {
        return switch (status) {
            case 401, 403 -> " (Zugriff verweigert)";
            case 404 -> " (nicht gefunden)";
            case 410 -> " (dauerhaft entfernt)";
            case 429 -> " (zu viele Anfragen)";
            default -> status >= 500 ? " (Serverfehler)" : "";
        };
    }

    private static void closeQuietly(InputStream in) {
        try {
            if (in != null) {
                in.close();
            }
        } catch (IOException ignored) {
            // nichts zu tun
        }
    }

    @Override
    public void close() {
        watchdog.shutdownNow();
        client.close();
    }
}
