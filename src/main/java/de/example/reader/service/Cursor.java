package de.example.reader.service;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;

/**
 * Cursor für die Paginierung: Base64 aus Sortierwert (z. B. {@code publishedAt}) und ID des letzten
 * Eintrags. Bleibt stabil, auch wenn neue Artikel eintreffen.
 */
public record Cursor(Instant key, Long id) {

    public String encode() {
        String raw = key.toString() + "|" + id;
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    public static Cursor decode(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            String raw = new String(Base64.getUrlDecoder().decode(value.strip()), StandardCharsets.UTF_8);
            int sep = raw.lastIndexOf('|');
            return new Cursor(Instant.parse(raw.substring(0, sep)), Long.parseLong(raw.substring(sep + 1)));
        } catch (RuntimeException e) {
            throw ApiException.badRequest("Ungültiger Cursor.");
        }
    }
}
