package de.example.reader.rules;

import java.time.Instant;
import java.util.List;

/**
 * Ergebnis von „Testen“ (FA-E.2.6).
 *
 * @param checked Anzahl geprüfter Artikel (höchstens 500)
 * @param matches Artikel, auf die die Regel zutreffen würde
 * @param ai      Prüfung der KI-Bedingungen (FA-E.2.8), {@code null} ohne KI-Bedingung
 */
public record RuleTestResult(int checked, List<Match> matches, AiCheck ai) {

    public RuleTestResult(int checked, List<Match> matches) {
        this(checked, matches, null);
    }

    public record Match(Long id, String feedTitle, String title, String link, Instant publishedAt) {
    }

    /**
     * @param checked   beantwortete Fragen an das Modell (auch aus dem Speicher)
     * @param unchecked offene Fragen; diese Artikel gelten als nicht getroffen
     * @param problem   Grund für offene Fragen
     */
    public record AiCheck(int checked, int unchecked, String problem) {
    }
}
