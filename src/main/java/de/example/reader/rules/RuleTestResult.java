package de.example.reader.rules;

import java.time.Instant;
import java.util.List;

/**
 * Ergebnis von „Testen“ (FA-E.2.6).
 *
 * @param checked Anzahl geprüfter Artikel (höchstens 500)
 * @param matches Artikel, auf die die Regel zutreffen würde
 */
public record RuleTestResult(int checked, List<Match> matches) {

    public record Match(Long id, String feedTitle, String title, String link, Instant publishedAt) {
    }
}
