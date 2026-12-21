package de.example.reader.process;

import org.jsoup.select.Evaluator;
import org.jsoup.select.QueryParser;
import org.jsoup.select.Selector;

/** Prüft CSS-Selektoren, bevor sie gespeichert werden. */
public final class Selectors {

    private Selectors() {
    }

    /**
     * @throws IllegalArgumentException mit einer Meldung für den Nutzer, wenn der Selektor ungültig ist
     */
    public static Evaluator parse(String selector) {
        if (selector == null || selector.isBlank()) {
            throw new IllegalArgumentException("Leerer Selektor.");
        }
        if (selector.length() > 500) {
            throw new IllegalArgumentException("Ein Selektor darf höchstens 500 Zeichen lang sein.");
        }
        try {
            return QueryParser.parse(selector.strip());
        } catch (Selector.SelectorParseException | IllegalArgumentException e) {
            throw new IllegalArgumentException("Ungültiger CSS-Selektor „" + selector.strip() + "“.");
        }
    }
}
