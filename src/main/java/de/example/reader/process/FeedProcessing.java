package de.example.reader.process;

import java.util.List;

/**
 * Einstellungen eines Abos, die den Inhalt verändern (FA-E.6.2, FA-E.6.3).
 *
 * @param fullText        Originalseite laden und den Haupttext übernehmen
 * @param contentSelector Selektor für den Haupttext statt der automatischen Erkennung
 * @param removeSelectors Elemente, die entfernt werden
 * @param rewriteRules    Umschreib-Regeln in ihrer Reihenfolge
 * @param userAgent       eigener User-Agent für Abruf und Volltext oder {@code null}
 */
public record FeedProcessing(
        boolean fullText,
        String contentSelector,
        List<String> removeSelectors,
        List<RewriteRule> rewriteRules,
        String userAgent) {

    public static final FeedProcessing NONE = new FeedProcessing(false, null, List.of(), List.of(), null);

    public FeedProcessing {
        removeSelectors = removeSelectors == null ? List.of() : List.copyOf(removeSelectors);
        rewriteRules = rewriteRules == null ? List.of() : List.copyOf(rewriteRules);
    }

    /** Verändert die Verarbeitung den Inhalt überhaupt? */
    public boolean changesContent() {
        return fullText || !removeSelectors.isEmpty() || !rewriteRules.isEmpty();
    }
}
