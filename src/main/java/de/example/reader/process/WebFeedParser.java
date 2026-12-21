package de.example.reader.process;

import de.example.reader.fetch.FetchResponse;
import de.example.reader.fetch.HtmlPages;
import de.example.reader.fetch.HtmlSanitizer;
import de.example.reader.fetch.ParsedEntry;
import de.example.reader.fetch.ParsedFeed;
import de.example.reader.fetch.TextUtils;
import de.example.reader.fetch.UrlUtils;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Entities;
import org.jsoup.select.Evaluator;
import org.springframework.stereotype.Component;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoField;
import java.time.temporal.TemporalAccessor;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Erzeugt einen Feed aus dem HTML einer Seite ohne RSS (Abschnitt 10.5). JavaScript wird nicht ausgeführt.
 */
@Component
public class WebFeedParser {

    /** Höchstzahl der Einträge je Seite, wie viele Feeds sie auch liefern. */
    static final int MAX_ITEMS = 200;

    /** Ein Eintrag der Vorschau; {@code missing} nennt fehlende Pflichtfelder, dann wurde er übersprungen. */
    public record PreviewItem(String title, String link, Instant publishedAt, boolean dateFound, String summary,
                              String imageUrl, List<String> missing) {
    }

    /** Ergebnis: der Feed mit gültigen Einträgen und alle Einträge für die Vorschau. */
    public record Result(ParsedFeed feed, List<PreviewItem> items) {
    }

    private final HtmlSanitizer sanitizer;

    public WebFeedParser(HtmlSanitizer sanitizer) {
        this.sanitizer = sanitizer;
    }

    /**
     * Prüft die Selektoren.
     *
     * @throws IllegalArgumentException mit einer Meldung für den Nutzer
     */
    public static void validate(ScraperConfig config) {
        if (config == null) {
            throw new IllegalArgumentException("Für eine Webseite ohne Feed fehlen die Selektoren.");
        }
        require(config.itemSelector(), "Eintrag");
        require(config.titleSelector(), "Titel");
        require(config.linkSelector(), "Link");
        for (String selector : new String[]{config.itemSelector(), config.titleSelector(), config.linkSelector(),
                config.dateSelector(), config.summarySelector(), config.imageSelector()}) {
            if (selector != null && !selector.isBlank()) {
                Selectors.parse(selector);
            }
        }
        if (config.dateFormat() != null && !config.dateFormat().isBlank()) {
            if (config.dateFormat().length() > 100) {
                throw new IllegalArgumentException("Das Datumsformat ist zu lang.");
            }
            try {
                DateTimeFormatter.ofPattern(config.dateFormat().strip(), Locale.GERMAN);
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("Ungültiges Datumsformat „" + config.dateFormat().strip() + "“.");
            }
        }
    }

    private static void require(String value, String label) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Der Selektor für „" + label + "“ fehlt.");
        }
    }

    public Result parse(FetchResponse response, ScraperConfig config, Instant fetchedAt, ZoneId zone) {
        validate(config);
        Document page = HtmlPages.parse(response);
        String base = response.finalUrl();
        List<PreviewItem> items = new ArrayList<>();
        List<ParsedEntry> entries = new ArrayList<>();
        Evaluator itemEval = Selectors.parse(config.itemSelector());
        for (Element item : page.select(itemEval)) {
            if (items.size() >= MAX_ITEMS) {
                break;
            }
            String title = text(item, config.titleSelector());
            String link = link(item, config.linkSelector(), base);
            Instant date = date(item, config.dateSelector(), config.dateFormat(), zone);
            String summary = text(item, config.summarySelector());
            String image = image(item, config.imageSelector(), base);
            List<String> missing = new ArrayList<>();
            if (title == null) {
                missing.add("Titel");
            }
            if (link == null) {
                missing.add("Link");
            }
            items.add(new PreviewItem(title, link, date, date != null, summary, image, missing));
            if (!missing.isEmpty()) {
                continue;
            }
            String content = summary == null ? null
                    : sanitizer.sanitize("<p>" + Entities.escape(summary) + "</p>", base);
            if (image != null) {
                String img = "<p><img src=\"" + Entities.escape(image) + "\" alt=\"\"></p>";
                content = sanitizer.sanitize(img + (content == null ? "" : content), base);
            }
            // FA-E.5.3: guid ist der absolute Link; ohne Datum gilt der Zeitpunkt des ersten Abrufs
            entries.add(new ParsedEntry(link, link, TextUtils.limit(title, 1000), null, content,
                    TextUtils.blankToNull(TextUtils.truncateAtWord(summary == null ? "" : summary, 500)),
                    image, date != null ? date : fetchedAt, List.of(), null));
        }
        String title = TextUtils.blankToNull(page.title());
        String origin = UrlUtils.origin(base);
        ParsedFeed feed = new ParsedFeed(TextUtils.limit(title, 500), TextUtils.limit(base, 2048), null,
                origin == null ? null : UrlUtils.faviconFor(origin), entries);
        return new Result(feed, items);
    }

    private static Element first(Element item, String selector) {
        if (selector == null || selector.isBlank()) {
            return null;
        }
        return item.selectFirst(Selectors.parse(selector));
    }

    private static String text(Element item, String selector) {
        Element e = first(item, selector);
        return e == null ? null : TextUtils.blankToNull(e.text());
    }

    private static String link(Element item, String selector, String base) {
        Element e = first(item, selector);
        if (e == null) {
            return null;
        }
        if (!e.hasAttr("href")) {
            e = e.selectFirst("a[href]");
            if (e == null) {
                return null;
            }
        }
        String url = UrlUtils.resolve(base, e.attr("href"));
        return url != null && UrlUtils.isHttpUrl(url) && url.length() <= 2048 ? url : null;
    }

    private static String image(Element item, String selector, String base) {
        Element e = first(item, selector);
        if (e == null) {
            return null;
        }
        if (!e.hasAttr("src")) {
            e = e.selectFirst("img[src]");
            if (e == null) {
                return null;
            }
        }
        String url = UrlUtils.resolve(base, e.attr("src"));
        return url != null && UrlUtils.isHttpUrl(url) && url.length() <= 2048 ? url : null;
    }

    static Instant date(Element item, String selector, String format, ZoneId zone) {
        Element e = first(item, selector);
        if (e == null) {
            return null;
        }
        return parseDate(e.hasAttr("datetime") ? e.attr("datetime") : e.text(), format, zone);
    }

    /**
     * Datum in einem vorgegebenen Format (deutsch, dann englisch), sonst ISO 8601, RFC 1123 oder
     * {@code d.M.yyyy [H:mm]}. Angaben ohne Zeitzone gelten in {@code zone}.
     */
    static Instant parseDate(String value, String format, ZoneId zone) {
        if (value == null || value.isBlank()) {
            return null;
        }
        value = value.strip();
        if (format != null && !format.isBlank()) {
            for (Locale locale : new Locale[]{Locale.GERMAN, Locale.ENGLISH}) {
                Instant parsed = parse(value, DateTimeFormatter.ofPattern(format.strip(), locale), zone);
                if (parsed != null) {
                    return parsed;
                }
            }
        }
        for (DateTimeFormatter f : new DateTimeFormatter[]{DateTimeFormatter.ISO_DATE_TIME, DateTimeFormatter.ISO_DATE,
                DateTimeFormatter.RFC_1123_DATE_TIME, DateTimeFormatter.ofPattern("d.M.yyyy[ H:mm]", Locale.GERMAN)}) {
            Instant parsed = parse(value, f, zone);
            if (parsed != null) {
                return parsed;
            }
        }
        return null;
    }

    private static Instant parse(String value, DateTimeFormatter formatter, ZoneId zone) {
        try {
            TemporalAccessor t = formatter.parse(value);
            if (t.isSupported(ChronoField.INSTANT_SECONDS)) {
                return Instant.from(t);
            }
            if (t.isSupported(ChronoField.HOUR_OF_DAY)) {
                return LocalDateTime.from(t).atZone(zone).toInstant();
            }
            return LocalDate.from(t).atStartOfDay(zone).toInstant();
        } catch (DateTimeException e) {
            return null;
        }
    }
}
