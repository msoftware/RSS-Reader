package de.example.reader.fetch;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.stereotype.Component;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Sucht in HTML-Seiten nach {@code <link rel="alternate">} mit RSS- oder Atom-Typ (FA-1.1). */
@Component
public class FeedDiscovery {

    private static final Set<String> FEED_TYPES = Set.of("application/rss+xml", "application/atom+xml");

    /** Prüft, ob eine Antwort eine HTML-Seite und kein Feed ist. */
    public boolean looksLikeHtml(FetchResponse response) {
        String contentType = response.contentType() == null ? "" : response.contentType().toLowerCase(Locale.ROOT);
        if (contentType.contains("html")) {
            return true;
        }
        if (contentType.contains("xml") || contentType.contains("rss") || contentType.contains("atom")) {
            return false;
        }
        int len = Math.min(response.body().length, 1024);
        String head = new String(response.body(), 0, len, StandardCharsets.ISO_8859_1).toLowerCase(Locale.ROOT).strip();
        return head.startsWith("<!doctype html") || head.startsWith("<html") || head.contains("<html");
    }

    public List<FeedCandidate> discover(FetchResponse response) {
        String html = new String(response.body(), charsetOf(response.contentType()));
        Document doc = Jsoup.parse(html, response.finalUrl());
        Set<String> seen = new LinkedHashSet<>();
        List<FeedCandidate> result = new ArrayList<>();
        for (Element link : doc.select("link[rel][type][href]")) {
            String rel = link.attr("rel").toLowerCase(Locale.ROOT);
            String type = link.attr("type").toLowerCase(Locale.ROOT).strip();
            if (!rel.contains("alternate") || !FEED_TYPES.contains(type)) {
                continue;
            }
            String url = link.absUrl("href");
            if (url.isBlank() || !UrlUtils.isHttpUrl(url) || !seen.add(url)) {
                continue;
            }
            String title = link.attr("title").strip();
            result.add(new FeedCandidate(url, title.isEmpty() ? url : title,
                    type.contains("atom") ? "atom" : "rss"));
        }
        return result;
    }

    static Charset charsetOf(String contentType) {
        if (contentType != null) {
            for (String part : contentType.split(";")) {
                String p = part.strip();
                if (p.toLowerCase(Locale.ROOT).startsWith("charset=")) {
                    try {
                        return Charset.forName(p.substring(8).replace("\"", "").strip());
                    } catch (RuntimeException ignored) {
                        // unbekannter Zeichensatz
                    }
                }
            }
        }
        return StandardCharsets.UTF_8;
    }
}
