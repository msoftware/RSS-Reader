package de.example.reader.service;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;

/**
 * Cursor für die Paginierung: Base64 aus Sortierwert (z. B. {@code publishedAt}, bei „Wichtig für dich“ der Score)
 * und ID des letzten Eintrags. Bleibt stabil, auch wenn neue Artikel eintreffen.
 *
 * @param key   Zeitpunkt, wenn nach Datum sortiert ist
 * @param score Score, wenn nach „Wichtig für dich“ sortiert ist (FA-K.9)
 */
public record Cursor(Instant key, Double score, Long id) {

    private static final String SCORE_PREFIX = "S";

    public Cursor(Instant key, Long id) {
        this(key, null, id);
    }

    public static Cursor ofScore(double score, Long id) {
        return new Cursor(null, score, id);
    }

    public String encode() {
        String raw = (score != null ? SCORE_PREFIX + score : key.toString()) + "|" + id;
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    public static Cursor decode(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            String raw = new String(Base64.getUrlDecoder().decode(value.strip()), StandardCharsets.UTF_8);
            int sep = raw.lastIndexOf('|');
            String key = raw.substring(0, sep);
            Long id = Long.parseLong(raw.substring(sep + 1));
            if (key.startsWith(SCORE_PREFIX)) {
                return new Cursor(null, Double.parseDouble(key.substring(SCORE_PREFIX.length())), id);
            }
            return new Cursor(Instant.parse(key), null, id);
        } catch (RuntimeException e) {
            throw ApiException.badRequest("Ungültiger Cursor.");
        }
    }
}
