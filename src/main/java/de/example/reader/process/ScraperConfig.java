package de.example.reader.process;

/**
 * Selektoren eines Web-Feeds (FA-E.5.1). Alle außer {@code itemSelector} gelten relativ zum Eintrag.
 *
 * @param itemSelector    Selektor für jeden Artikel (Pflicht)
 * @param titleSelector   Titel (Pflicht)
 * @param linkSelector    Link, Attribut {@code href} (Pflicht)
 * @param dateSelector    Datum, Attribut {@code datetime} oder Text
 * @param dateFormat      Muster für {@link java.time.format.DateTimeFormatter}, z. B. {@code dd.MM.yyyy}
 * @param summarySelector Zusammenfassung
 * @param imageSelector   Bild, Attribut {@code src}
 */
public record ScraperConfig(
        String itemSelector,
        String titleSelector,
        String linkSelector,
        String dateSelector,
        String dateFormat,
        String summarySelector,
        String imageSelector) {
}
