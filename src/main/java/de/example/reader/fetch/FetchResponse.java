package de.example.reader.fetch;

/**
 * Ergebnis eines HTTP-Abrufs.
 *
 * @param notModified  Server antwortete mit 304
 * @param body         Inhalt (leer bei 304)
 * @param contentType  Content-Type-Header
 * @param etag         ETag der Antwort
 * @param lastModified Last-Modified der Antwort
 * @param finalUrl     URL nach allen Weiterleitungen
 * @param permanentUrl neue dauerhafte URL nach 301/308, sonst {@code null}
 */
public record FetchResponse(
        boolean notModified,
        byte[] body,
        String contentType,
        String etag,
        String lastModified,
        String finalUrl,
        String permanentUrl) {
}
