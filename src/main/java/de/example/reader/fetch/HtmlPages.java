package de.example.reader.fetch;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Locale;

/** Liest geladene HTML-Seiten mit dem richtigen Zeichensatz. */
public final class HtmlPages {

    private HtmlPages() {
    }

    /**
     * Zeichensatz aus dem Content-Type, sonst aus BOM oder {@code <meta charset>}, sonst UTF-8.
     */
    public static Document parse(FetchResponse response) {
        String charset = null;
        if (response.contentType() != null) {
            for (String part : response.contentType().split(";")) {
                String p = part.strip();
                if (p.toLowerCase(Locale.ROOT).startsWith("charset=")) {
                    charset = p.substring(8).replace("\"", "").strip();
                }
            }
        }
        try {
            return Jsoup.parse(new ByteArrayInputStream(response.body()), charset, response.finalUrl());
        } catch (IllegalArgumentException e) {
            // unbekannter Zeichensatz im Header
            try {
                return Jsoup.parse(new ByteArrayInputStream(response.body()), null, response.finalUrl());
            } catch (IOException io) {
                throw new UncheckedIOException(io);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
