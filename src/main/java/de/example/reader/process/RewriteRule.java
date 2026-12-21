package de.example.reader.process;

/**
 * Umschreib-Regel eines Abos (FA-E.6.3).
 *
 * @param type        Art der Regel
 * @param selector    CSS-Selektor für {@link Type#REMOVE}
 * @param target      Titel oder Inhalt für {@link Type#REPLACE}
 * @param pattern     regulärer Ausdruck (RE2/J) für {@link Type#REPLACE}
 * @param replacement Ersatz für {@link Type#REPLACE}, {@code $1} usw. für Gruppen
 */
public record RewriteRule(Type type, String selector, Target target, String pattern, String replacement) {

    public enum Type {
        /** Elemente per Selektor entfernen. */
        REMOVE,
        /** Text per regulärem Ausdruck ersetzen. */
        REPLACE,
        /** Bild aus Enclosure oder media:thumbnail oben einfügen. */
        INSERT_IMAGE
    }

    public enum Target {
        TITLE, CONTENT
    }
}
