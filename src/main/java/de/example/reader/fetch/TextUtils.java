package de.example.reader.fetch;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** Text- und Hash-Hilfen. */
public final class TextUtils {

    private TextUtils() {
    }

    public static String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Kürzt einen Text an einer Wortgrenze auf höchstens {@code max} Zeichen (inklusive „…“). */
    public static String truncateAtWord(String text, int max) {
        if (text == null) {
            return null;
        }
        String normalized = text.replaceAll("\\s+", " ").strip();
        if (normalized.length() <= max) {
            return normalized;
        }
        String cut = limit(normalized, max - 1);
        int space = cut.lastIndexOf(' ');
        if (space > max / 2) {
            cut = cut.substring(0, space);
        }
        return cut.stripTrailing() + "…";
    }

    /**
     * Schneidet ohne Rücksicht auf Wortgrenzen ab, z. B. für Datenbankspalten. {@code max} zählt wie dort
     * UTF-16-Einheiten; ein Emoji am Ende wird nicht halbiert, sondern weggelassen.
     */
    public static String limit(String text, int max) {
        if (text == null) {
            return null;
        }
        if (text.length() <= max) {
            return text;
        }
        boolean splitsPair = max > 0 && Character.isHighSurrogate(text.charAt(max - 1))
                && Character.isLowSurrogate(text.charAt(max));
        return text.substring(0, splitsPair ? max - 1 : max);
    }

    public static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
