package de.example.reader.process;

import com.google.re2j.Pattern;
import de.example.reader.fetch.HtmlSanitizer;
import de.example.reader.fetch.TextUtils;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Wendet die Inhalts-Einstellungen eines Abos auf einen Artikel an (FA-E.6.2, FA-E.6.3) und berechnet
 * Zusammenfassung und Lesezeit (FA-E.7.1). Reihenfolge: Volltext statt Feed-Inhalt, Entfernen-Selektoren,
 * dann die Umschreib-Regeln in ihrer Reihenfolge, zum Schluss erneut bereinigen.
 */
@Component
public class ContentProcessor {

    private static final Logger log = LoggerFactory.getLogger(ContentProcessor.class);

    /** Ergebnis der Verarbeitung. */
    public record Result(String title, String content, String summary, Integer readingTimeMinutes) {
    }

    private final HtmlSanitizer sanitizer;

    public ContentProcessor(HtmlSanitizer sanitizer) {
        this.sanitizer = sanitizer;
    }

    /**
     * @param processing  Einstellungen des Abos
     * @param title       Titel aus dem Feed
     * @param feedContent bereinigter Inhalt aus dem Feed
     * @param fullText    bereinigter Haupttext der Originalseite oder {@code null}
     * @param imageUrl    Bild aus Enclosure, media:thumbnail oder Inhalt
     * @param baseUrl     Basis für relative URLs
     */
    public Result process(FeedProcessing processing, String title, String feedContent, String fullText,
                          String imageUrl, String baseUrl) {
        String html = processing.fullText() && fullText != null ? fullText : feedContent;
        String newTitle = title;
        if (!processing.removeSelectors().isEmpty() || !processing.rewriteRules().isEmpty()) {
            Document doc = fragment(html, baseUrl);
            for (String selector : processing.removeSelectors()) {
                remove(doc, selector);
            }
            for (RewriteRule rule : processing.rewriteRules()) {
                switch (rule.type()) {
                    case REMOVE -> remove(doc, rule.selector());
                    case REPLACE -> {
                        if (rule.target() == RewriteRule.Target.TITLE) {
                            newTitle = replace(newTitle, rule);
                        } else {
                            doc = fragment(replace(doc.body().html(), rule), baseUrl);
                        }
                    }
                    case INSERT_IMAGE -> insertImage(doc, imageUrl);
                }
            }
            html = sanitizer.sanitize(doc.body().html(), baseUrl);
        }
        newTitle = TextUtils.limit(TextUtils.blankToNull(newTitle), 1000);
        String summary = null;
        if (html != null) {
            summary = TextUtils.blankToNull(TextUtils.truncateAtWord(sanitizer.toPlainText(html), 500));
        }
        return new Result(newTitle, html, summary, ReadingTime.ofHtml(html));
    }

    private static Document fragment(String html, String baseUrl) {
        Document doc = Jsoup.parseBodyFragment(html == null ? "" : html, baseUrl == null ? "" : baseUrl);
        doc.outputSettings().prettyPrint(false);
        return doc;
    }

    private static void remove(Document doc, String selector) {
        try {
            doc.select(Selectors.parse(selector)).remove();
        } catch (IllegalArgumentException e) {
            log.debug("Selektor übersprungen: {}", e.getMessage());
        }
    }

    private static String replace(String text, RewriteRule rule) {
        if (text == null || rule.pattern() == null) {
            return text;
        }
        try {
            return Pattern.compile(rule.pattern()).matcher(text)
                    .replaceAll(rule.replacement() == null ? "" : rule.replacement());
        } catch (RuntimeException e) {
            log.debug("Umschreib-Regel übersprungen: {}", e.getMessage());
            return text;
        }
    }

    private static void insertImage(Document doc, String imageUrl) {
        if (imageUrl == null) {
            return;
        }
        for (Element img : doc.select("img[src]")) {
            if (imageUrl.equals(img.absUrl("src")) || imageUrl.equals(img.attr("src"))) {
                return; // schon im Inhalt
            }
        }
        doc.body().prependElement("p").appendElement("img").attr("src", imageUrl).attr("alt", "");
    }
}
