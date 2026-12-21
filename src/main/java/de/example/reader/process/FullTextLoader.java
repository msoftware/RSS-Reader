package de.example.reader.process;

import de.example.reader.fetch.FetchException;
import de.example.reader.fetch.FetchResponse;
import de.example.reader.fetch.HtmlPages;
import de.example.reader.fetch.HtmlSanitizer;
import de.example.reader.fetch.HttpFetcher;
import de.example.reader.fetch.UrlUtils;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * „Volltext laden“ (FA-K.1): lädt die Originalseite unter denselben Limits wie den Feed und zieht den
 * Haupttext heraus. Scheitert das, bleibt der Inhalt aus dem Feed.
 */
@Component
public class FullTextLoader {

    private static final Logger log = LoggerFactory.getLogger(FullTextLoader.class);
    private static final int PARALLEL = 4;

    private final HttpFetcher fetcher;
    private final HtmlSanitizer sanitizer;
    private final ExecutorService executor;

    public FullTextLoader(HttpFetcher fetcher, HtmlSanitizer sanitizer) {
        this.fetcher = fetcher;
        this.sanitizer = sanitizer;
        AtomicInteger counter = new AtomicInteger();
        this.executor = Executors.newFixedThreadPool(PARALLEL, r -> {
            Thread t = new Thread(r, "full-text-" + counter.incrementAndGet());
            t.setDaemon(true);
            return t;
        });
    }

    @PreDestroy
    void shutdown() {
        executor.shutdownNow();
    }

    /** Haupttext einer Seite, bereinigt, oder {@code null}. */
    public String load(String url, FeedProcessing processing) {
        if (url == null || !UrlUtils.isHttpUrl(url)) {
            return null;
        }
        try {
            FetchResponse response = fetcher.fetch(url, null, null, processing.userAgent());
            String html = ReadabilityExtractor.extract(HtmlPages.parse(response), processing.contentSelector());
            return html == null ? null : sanitizer.sanitize(html, response.finalUrl());
        } catch (FetchException | RuntimeException e) {
            log.debug("Volltext für {} nicht geladen: {}", url, e.getMessage());
            return null;
        }
    }

    /**
     * Lädt mehrere Seiten parallel.
     *
     * @param urls Schlüssel → URL
     * @return Schlüssel → Haupttext, nur für erfolgreich geladene Seiten
     */
    public <K> Map<K, String> loadAll(Map<K, String> urls, FeedProcessing processing) {
        Map<K, Future<String>> futures = new HashMap<>();
        urls.forEach((key, url) -> futures.put(key, executor.submit(() -> load(url, processing))));
        Map<K, String> result = new HashMap<>();
        for (Map.Entry<K, Future<String>> entry : futures.entrySet()) {
            try {
                String html = entry.getValue().get();
                if (html != null) {
                    result.put(entry.getKey(), html);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            } catch (ExecutionException e) {
                log.debug("Volltext fehlgeschlagen: {}", e.getMessage());
            }
        }
        return result;
    }
}
