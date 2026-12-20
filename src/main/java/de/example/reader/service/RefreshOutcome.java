package de.example.reader.service;

/**
 * Ergebnis eines Abrufs.
 *
 * @param status      {@code OK}, {@code NOT_MODIFIED}, {@code ERROR} oder {@code SKIPPED}
 * @param newArticles Anzahl neuer Artikel
 * @param error       Fehlermeldung bei {@code ERROR}
 */
public record RefreshOutcome(Long feedId, String status, int newArticles, String error) {
}
