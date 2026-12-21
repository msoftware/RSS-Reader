package de.example.reader.ai;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;
import org.jsoup.safety.Cleaner;
import org.jsoup.safety.Safelist;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * HTML für die Übersetzung (FA-K.12): Struktur wie Tabellen, Listen und Überschriften bleibt erhalten.
 *
 * <p>Ans Modell geht ein schlankes HTML ohne Bilder und ohne Attribute. Links werden durch Platzhalter
 * {@code href="#1"} ersetzt: Das spart Tokens, und das Modell kann keine Adresse verfälschen. Die Antwort
 * wird streng bereinigt; nur Platzhalter-Links bekommen ihre Adresse zurück, alle anderen Links werden
 * zu Text.
 */
final class TranslationHtml {

    /** Vorbereitetes HTML und die Adressen hinter den Platzhaltern {@code #1}, {@code #2}, … */
    record Prepared(String html, List<String> links, boolean truncated) {
    }

    private static final Set<String> ALLOWED = Set.of("p", "h1", "h2", "h3", "h4", "h5", "h6", "ul", "ol", "li",
            "dl", "dt", "dd", "table", "caption", "thead", "tbody", "tfoot", "tr", "th", "td", "blockquote", "pre",
            "code", "strong", "em", "b", "i", "u", "s", "del", "ins", "mark", "sub", "sup", "small", "a", "br", "hr",
            "figcaption");

    /** Elemente ohne übersetzbaren Text, die samt Inhalt wegfallen. */
    private static final String DROPPED = "img, picture, source, video, audio, iframe, svg, math, script, style, "
            + "noscript, object, embed, form, button, input, select, textarea, template";

    private static final Safelist SAFELIST = Safelist.none()
            .addTags(ALLOWED.toArray(String[]::new))
            .addAttributes("a", "href")
            .addAttributes("td", "colspan", "rowspan")
            .addAttributes("th", "colspan", "rowspan");

    private static final Pattern PLACEHOLDER = Pattern.compile("#(\\d{1,4})");
    private static final Pattern SPAN = Pattern.compile("\\d{1,3}");
    private static final Pattern FENCE = Pattern.compile("^```[a-zA-Z]*\\s*\\n([\\s\\S]*?)\\n?```\\s*$");

    private TranslationHtml() {
    }

    /**
     * @param html     bereinigtes Artikel-HTML oder Klartext
     * @param maxChars Obergrenze für das vorbereitete HTML; abgeschnitten wird nur zwischen ganzen Blöcken
     */
    static Prepared prepare(String html, int maxChars) {
        if (html == null || html.isBlank()) {
            return new Prepared("", List.of(), false);
        }
        Document doc = Jsoup.parseBodyFragment(html);
        doc.outputSettings().prettyPrint(false);
        Element body = doc.body();
        body.select(DROPPED).remove();

        List<String> links = new ArrayList<>();
        List<Element> elements = new ArrayList<>(body.getAllElements());
        elements.removeFirst(); // body
        for (Element e : elements.reversed()) {
            String tag = e.normalName();
            if (!ALLOWED.contains(tag)) {
                e.unwrap();
                continue;
            }
            String href = tag.equals("a") ? e.absUrl("href") : "";
            String colspan = e.attr("colspan");
            String rowspan = e.attr("rowspan");
            e.clearAttributes();
            if (tag.equals("a")) {
                if (href.startsWith("http://") || href.startsWith("https://") || href.startsWith("mailto:")) {
                    links.add(href);
                    e.attr("href", "#" + links.size());
                } else {
                    e.unwrap();
                }
            } else if (tag.equals("td") || tag.equals("th")) {
                keepSpan(e, "colspan", colspan);
                keepSpan(e, "rowspan", rowspan);
            }
        }
        // Absätze, die nur ein Bild enthielten, sind jetzt leer
        body.select("p, figcaption, h1, h2, h3, h4, h5, h6, li").forEach(e -> {
            if (!e.hasText() && e.select("br, hr").isEmpty()) {
                e.remove();
            }
        });
        collapseWhitespace(body);

        StringBuilder out = new StringBuilder();
        boolean truncated = false;
        for (Node node : body.childNodes()) {
            String part = node.outerHtml();
            if (!out.isEmpty() && out.length() + part.length() > maxChars) {
                truncated = true;
                break;
            }
            out.append(part);
        }
        return new Prepared(out.toString().strip(), List.copyOf(links), truncated);
    }

    /**
     * Bereinigt die Antwort des Modells und setzt die Adressen der Platzhalter-Links wieder ein.
     *
     * @param links Adressen aus {@link #prepare}
     */
    static String restore(String modelHtml, List<String> links) {
        String html = modelHtml == null ? "" : modelHtml.strip();
        Matcher fence = FENCE.matcher(html);
        if (fence.matches()) {
            html = fence.group(1).strip(); // Manche Modelle setzen das HTML in einen Markdown-Codeblock
        }
        if (html.isEmpty()) {
            return "";
        }
        Document clean = new Cleaner(SAFELIST).clean(Jsoup.parseBodyFragment(html));
        clean.outputSettings().prettyPrint(false);
        for (Element a : clean.select("a")) {
            Matcher m = PLACEHOLDER.matcher(a.attr("href"));
            int index = m.matches() ? Integer.parseInt(m.group(1)) : 0;
            if (index < 1 || index > links.size()) {
                a.unwrap();
                continue;
            }
            a.attr("href", links.get(index - 1));
            a.attr("target", "_blank");
            a.attr("rel", "noopener noreferrer");
        }
        for (Element cell : clean.select("td, th")) {
            keepSpan(cell, "colspan", cell.attr("colspan"));
            keepSpan(cell, "rowspan", cell.attr("rowspan"));
        }
        return clean.body().html().strip();
    }

    private static void keepSpan(Element cell, String name, String value) {
        if (SPAN.matcher(value).matches() && !value.equals("1")) {
            cell.attr(name, value);
        } else {
            cell.removeAttr(name);
        }
    }

    /** Zeilenumbrüche und Einrückungen aus dem Quelltext kosten nur Tokens; in {@code pre} bleiben sie. */
    private static void collapseWhitespace(Element root) {
        for (TextNode text : root.textNodes()) {
            text.text(text.getWholeText().replaceAll("\\s+", " "));
        }
        for (Element child : root.children()) {
            if (!child.normalName().equals("pre")) {
                collapseWhitespace(child);
            }
        }
    }
}
