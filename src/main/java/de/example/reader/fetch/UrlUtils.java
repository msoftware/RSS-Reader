package de.example.reader.fetch;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

/** Hilfsfunktionen für URLs. Erlaubt sind nur {@code http} und {@code https}. */
public final class UrlUtils {

    private UrlUtils() {
    }

    /**
     * Wandelt eine Nutzereingabe in eine absolute http(s)-URL um. Fehlt das Schema, wird
     * {@code https://} ergänzt.
     */
    public static String normalizeUserUrl(String input) throws FetchException {
        if (input == null || input.isBlank()) {
            throw new FetchException("Bitte eine Adresse angeben.");
        }
        String url = input.strip();
        if (!url.contains("://")) {
            if (url.contains(":") && !url.matches("^[^/]+:\\d+.*")) {
                throw new FetchException("Nur Adressen mit http oder https werden unterstützt.");
            }
            url = "https://" + url;
        }
        return toHttpUri(url).toString();
    }

    /** Prüft, dass die URL absolut ist und {@code http} oder {@code https} verwendet. */
    public static URI toHttpUri(String url) throws FetchException {
        URI uri;
        try {
            uri = new URI(url.strip());
        } catch (URISyntaxException e) {
            try {
                // Häufiger Fall: Leerzeichen oder Umlaute in der URL
                uri = new URI(url.strip().replace(" ", "%20"));
            } catch (URISyntaxException e2) {
                throw new FetchException("Ungültige Adresse: " + url);
            }
        }
        return requireHttp(uri);
    }

    public static URI requireHttp(URI uri) throws FetchException {
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equals("http") && !scheme.equals("https")) {
            throw new FetchException("Nur Adressen mit http oder https werden unterstützt.");
        }
        if (uri.getHost() == null || uri.getHost().isBlank()) {
            throw new FetchException("Ungültige Adresse: " + uri);
        }
        return uri;
    }

    public static boolean isHttpUrl(String url) {
        if (url == null) {
            return false;
        }
        try {
            toHttpUri(url);
            return true;
        } catch (FetchException e) {
            return false;
        }
    }

    /** Löst eine evtl. relative URL gegen eine Basis auf. Liefert {@code null}, wenn das nicht geht. */
    public static String resolve(String base, String href) {
        if (href == null || href.isBlank()) {
            return null;
        }
        try {
            URI target = new URI(href.strip().replace(" ", "%20"));
            if (target.isAbsolute()) {
                return target.toString();
            }
            if (base == null || base.isBlank()) {
                return null;
            }
            return new URI(base.strip().replace(" ", "%20")).resolve(target).toString();
        } catch (URISyntaxException | IllegalArgumentException e) {
            return null;
        }
    }

    /** {@code https://host/} zu einer URL oder {@code null}. */
    public static String origin(String url) {
        if (url == null) {
            return null;
        }
        try {
            URI uri = toHttpUri(url);
            return uri.getScheme() + "://" + uri.getRawAuthority() + "/";
        } catch (FetchException e) {
            return null;
        }
    }

    /** {@code https://host/favicon.ico} zur Website. */
    public static String faviconFor(String siteUrl) {
        if (siteUrl == null) {
            return null;
        }
        try {
            URI uri = toHttpUri(siteUrl);
            return uri.getScheme() + "://" + uri.getRawAuthority() + "/favicon.ico";
        } catch (FetchException e) {
            return null;
        }
    }
}
