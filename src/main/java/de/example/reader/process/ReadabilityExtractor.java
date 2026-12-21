package de.example.reader.process;

import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Zieht den Haupttext aus einer HTML-Seite (FA-K.1), nach dem Vorbild der Readability-Heuristik:
 * Absätze bewerten ihre Eltern nach Textmenge und Kommas, Klassen und IDs wie „comment“ oder
 * „sidebar“ ziehen ab, „article“ oder „content“ geben Punkte, viele Links mindern die Bewertung.
 */
public final class ReadabilityExtractor {

    /** Unter so vielen Zeichen Text gilt die Erkennung als gescheitert. */
    static final int MIN_TEXT = 200;

    private static final Pattern UNLIKELY = Pattern.compile(
            "banner|breadcrumb|combx|comment|community|cookie|disqus|extra|footer|gdpr|header|legends|menu|"
                    + "modal|nav|newsletter|pager|pagination|popup|promo|related|remark|rss|share|shoutbox|sidebar|"
                    + "skyscraper|social|sponsor|subscribe|teaser-list|tool|widget|advert|^ad-|-ad$|\\bads?\\b");
    private static final Pattern MAYBE = Pattern.compile("and|article|body|column|content|main|shadow|story|text|post");
    private static final Pattern POSITIVE = Pattern.compile(
            "article|body|content|entry|hentry|h-entry|main|page|post|text|blog|story|prose");
    private static final Pattern NEGATIVE = Pattern.compile(
            "hidden|^hid$|banner|combx|comment|com-|contact|footer|footnote|masthead|media|meta|outbrain|promo|"
                    + "related|scroll|share|shoutbox|sidebar|skyscraper|sponsor|shopping|tags|tool|widget|advert");

    private ReadabilityExtractor() {
    }

    /**
     * @param page            die geladene Seite (wird verändert)
     * @param contentSelector Selektor für den Haupttext oder {@code null} für die automatische Erkennung
     * @return HTML des Haupttexts (noch nicht bereinigt) oder {@code null}, wenn nichts Brauchbares gefunden wurde
     */
    public static String extract(Document page, String contentSelector) {
        if (contentSelector != null && !contentSelector.isBlank()) {
            Elements selected = page.select(Selectors.parse(contentSelector));
            if (selected.isEmpty()) {
                return null;
            }
            StringBuilder html = new StringBuilder();
            selected.forEach(e -> html.append(e.outerHtml()));
            return html.toString();
        }
        page.select("script, style, noscript, template, iframe, nav, aside, form, button, input, select, "
                + "textarea, svg, canvas, dialog, [hidden], [aria-hidden=true], [role=navigation], "
                + "[role=complementary], [role=banner], [role=contentinfo]").remove();
        Element body = page.body();
        if (body == null) {
            return null;
        }

        // Deutliche Auszeichnungen haben Vorrang
        for (String query : new String[]{"[itemprop=articleBody]", "article", "main", "[role=main]"}) {
            Elements found = body.select(query);
            if (found.size() == 1 && found.first().text().length() >= MIN_TEXT) {
                Element candidate = found.first();
                cleanUnlikely(candidate);
                return candidate.text().length() >= MIN_TEXT ? candidate.outerHtml() : null;
            }
        }

        cleanUnlikely(body);
        Map<Element, Double> scores = new HashMap<>();
        for (Element paragraph : body.select("p, pre, td, blockquote, li")) {
            String text = paragraph.text();
            if (text.length() < 25) {
                continue;
            }
            double score = 1 + text.split(",").length - 1 + Math.min(text.length() / 100.0, 3);
            Element parent = paragraph.parent();
            if (parent == null || parent == body.parent()) {
                continue;
            }
            scores.merge(parent, score + initialScore(parent), (a, b) -> a + score);
            Element grandparent = parent.parent();
            if (grandparent != null && grandparent != body.parent()) {
                scores.merge(grandparent, score / 2 + initialScore(grandparent), (a, b) -> a + score / 2);
            }
        }
        Element best = null;
        double bestScore = 0;
        for (Map.Entry<Element, Double> entry : scores.entrySet()) {
            double score = entry.getValue() * (1 - linkDensity(entry.getKey()));
            if (score > bestScore) {
                best = entry.getKey();
                bestScore = score;
            }
        }
        if (best == null || best.text().length() < MIN_TEXT) {
            return null;
        }
        return best.outerHtml();
    }

    private static void cleanUnlikely(Element root) {
        for (Element element : root.select("*")) {
            if (element == root || element.parent() == null) {
                continue;
            }
            String classAndId = (element.className() + " " + element.id()).toLowerCase(Locale.ROOT);
            if (classAndId.isBlank() || element.tagName().equals("body") || element.tagName().equals("article")) {
                continue;
            }
            if (UNLIKELY.matcher(classAndId).find() && !MAYBE.matcher(classAndId).find()
                    && element.select("article, [itemprop=articleBody]").isEmpty()) {
                element.remove();
            }
        }
    }

    private static double initialScore(Element element) {
        double score = switch (element.tagName()) {
            case "article" -> 10;
            case "div", "section" -> 5;
            case "pre", "td", "blockquote" -> 3;
            case "ol", "ul", "dl", "dd", "dt", "li", "form" -> -3;
            case "h1", "h2", "h3", "h4", "h5", "h6", "th", "header" -> -5;
            default -> 0;
        };
        String classAndId = (element.className() + " " + element.id()).toLowerCase(Locale.ROOT);
        if (POSITIVE.matcher(classAndId).find()) {
            score += 25;
        }
        if (NEGATIVE.matcher(classAndId).find()) {
            score -= 25;
        }
        return score;
    }

    private static double linkDensity(Element element) {
        int total = element.text().length();
        if (total == 0) {
            return 1;
        }
        int links = 0;
        for (Element link : element.select("a")) {
            links += link.text().length();
        }
        return (double) links / total;
    }
}
