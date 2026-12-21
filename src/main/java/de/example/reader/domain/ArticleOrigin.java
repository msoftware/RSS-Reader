package de.example.reader.domain;

/** Herkunft eines Artikels (FA-E.4.3). */
public enum ArticleOrigin {
    /** Aus einem Abo. */
    FEED,
    /** Über „Seite speichern“ angelegt, ohne Abo. */
    PAGE
}
