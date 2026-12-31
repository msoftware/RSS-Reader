package de.example.reader.process;

import de.example.reader.fetch.FetchResponse;
import de.example.reader.fetch.HtmlPages;
import de.example.reader.fetch.HtmlSanitizer;
import de.example.reader.fetch.TextUtils;
import de.example.reader.fetch.UrlUtils;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Entities;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.ZoneId;

/**
 * Liest eine gespeicherte Webseite aus (FA-E.4.2): Titel, Autor, Datum und Vorschaubild aus den
 * Metadaten, den Haupttext mit dem Readability-Extraktor.
 */
@Component
public class PageExtractor {

    /** Ergebnis; {@code content} ist bereinigt, alle Felder außer {@code title} können {@code null} sein. */
    public record Page(String title, String author, Instant publishedAt, String imageUrl, String content,
                       String summary, Integer readingTimeMinutes) {
    }

    private final HtmlSanitizer sanitizer;
    private final ContentProcessor processor;

    public PageExtractor(HtmlSanitizer sanitizer, ContentProcessor processor) {
        this.sanitizer = sanitizer;
        this.processor = processor;
    }

    public Page extract(FetchResponse response, ZoneId zone) {
        Document doc = HtmlPages.parse(response);
        String base = response.finalUrl();
        // Metadaten zuerst: der Extraktor verändert das Dokument
        String title = firstMeta(doc, "meta[property=og:title]", "meta[name=twitter:title]");
        if (title == null) {
            title = TextUtils.blankToNull(doc.title());
        }
        if (title == null) {
            Element h1 = doc.selectFirst("h1");
            title = h1 == null ? null : TextUtils.blankToNull(h1.text());
        }
        String author = firstMeta(doc, "meta[name=author]", "meta[property=article:author]",
                "meta[name=twitter:creator]");
        if (author != null && (UrlUtils.isHttpUrl(author) || author.startsWith("/"))) {
            author = null; // article:author ist oft ein Profil-Link
        }
        Instant published = WebFeedParser.parseDate(firstMeta(doc, "meta[property=article:published_time]",
                "meta[itemprop=datePublished]", "meta[name=date]", "meta[name=dc.date]"), null, zone);
        if (published == null) {
            published = firstTime(doc, zone);
        }
        String description = firstMeta(doc, "meta[property=og:description]", "meta[name=description]");
        String image = image(doc, base);

        String html = sanitizer.sanitize(withoutTitleHeading(ReadabilityExtractor.extract(doc, null), title), base);
        if (html == null && description != null) {
            html = "<p>" + Entities.escape(description) + "</p>";
        }
        ContentProcessor.Result result = processor.process(FeedProcessing.NONE, title, html, null, image, base);
        if (image == null && result.content() != null) {
            image = sanitizer.firstImage(result.content());
        }
        return new Page(result.title(), TextUtils.limit(author, 500), published, image,
                result.content(), result.summary(), result.readingTimeMinutes());
    }

    /**
     * Erstes lesbares {@code time[datetime]}, zuerst im Artikel. Die Selektoren laufen einzeln: Eine gemeinsame
     * Liste liefert den ersten Treffer im Dokument, also oft ein Datum aus dem Seitenkopf.
     */
    private static Instant firstTime(Document doc, ZoneId zone) {
        for (String selector : new String[]{"article time[datetime]", "time[datetime][pubdate]", "time[datetime]"}) {
            for (Element time : doc.select(selector)) {
                Instant date = WebFeedParser.parseDate(time.attr("datetime"), null, zone);
                if (date != null) {
                    return date;
                }
            }
        }
        return null;
    }

    /** Die Überschrift mit dem Titel steht schon über dem Artikel; im Text wäre sie doppelt. */
    static String withoutTitleHeading(String html, String title) {
        if (html == null || title == null) {
            return html;
        }
        Document fragment = Jsoup.parseBodyFragment(html);
        fragment.outputSettings().prettyPrint(false);
        Element heading = fragment.selectFirst("h1, h2");
        if (heading != null && normalize(heading.text()).equals(normalize(title))) {
            heading.remove();
            return fragment.body().html();
        }
        return html;
    }

    private static String normalize(String text) {
        return text.strip().replaceAll("\\s+", " ").toLowerCase(java.util.Locale.ROOT);
    }

    private static String image(Document doc, String base) {
        String value = firstMeta(doc, "meta[property=og:image]", "meta[property=og:image:url]",
                "meta[name=twitter:image]");
        String url = value == null ? null : UrlUtils.resolve(base, value);
        return url != null && UrlUtils.isHttpUrl(url) && url.length() <= 2048 ? url : null;
    }

    private static String firstMeta(Document doc, String... selectors) {
        for (String selector : selectors) {
            for (Element meta : doc.select(selector)) {
                String content = TextUtils.blankToNull(meta.attr("content"));
                if (content != null) {
                    return content.strip();
                }
            }
        }
        return null;
    }
}
