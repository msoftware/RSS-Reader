package de.example.reader.fetch;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.safety.Cleaner;
import org.jsoup.safety.Safelist;
import org.springframework.stereotype.Component;

/**
 * Bereinigt HTML aus Feeds (FA-2.6): entfernt {@code script}, {@code style}, {@code iframe},
 * {@code object}, {@code form} und alle {@code on*}-Attribute, macht relative URLs absolut,
 * öffnet Links in neuem Tab und lädt Bilder verzögert.
 */
@Component
public class HtmlSanitizer {

    private static final Safelist SAFELIST = Safelist.relaxed()
            .addTags("figure", "figcaption", "hr", "s", "del", "ins", "mark", "abbr", "small", "time")
            .addAttributes("abbr", "title")
            .addAttributes("time", "datetime")
            .addAttributes("img", "srcset")
            .addProtocols("a", "href", "http", "https", "mailto")
            .preserveRelativeLinks(false);

    /**
     * @param html    HTML aus dem Feed, kann {@code null} sein
     * @param baseUri Basis für relative URLs (Link des Artikels oder der Website)
     * @return bereinigtes HTML oder {@code null}
     */
    public String sanitize(String html, String baseUri) {
        if (html == null || html.isBlank()) {
            return null;
        }
        Document dirty = Jsoup.parseBodyFragment(html, baseUri == null ? "" : baseUri);
        Document clean = new Cleaner(SAFELIST).clean(dirty);
        clean.outputSettings().prettyPrint(false);

        for (Element link : clean.select("a")) {
            if (!link.hasAttr("href")) {
                link.unwrap();
                continue;
            }
            link.attr("target", "_blank");
            link.attr("rel", "noopener noreferrer");
        }
        for (Element img : clean.select("img")) {
            if (!img.hasAttr("src")) {
                img.remove();
                continue;
            }
            img.removeAttr("srcset");
            img.attr("loading", "lazy");
        }
        String result = clean.body().html().strip();
        return result.isEmpty() ? null : result;
    }

    /** Klartext eines HTML-Fragments. */
    public String toPlainText(String html) {
        if (html == null || html.isBlank()) {
            return "";
        }
        return Jsoup.parseBodyFragment(html).text().strip();
    }

    /** Erstes Bild in bereinigtem HTML. */
    public String firstImage(String sanitizedHtml) {
        if (sanitizedHtml == null) {
            return null;
        }
        Element img = Jsoup.parseBodyFragment(sanitizedHtml).selectFirst("img[src]");
        return img == null ? null : img.attr("src");
    }
}
