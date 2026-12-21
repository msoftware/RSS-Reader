package de.example.reader.domain;

/** Lesesignale für „Wichtig für dich“ (FA-K.9). */
public enum ReadingSignalType {
    STAR, SAVE, OPEN_ORIGINAL, EXPAND,
    /** Nur überscrollt: beim Scrollen als gelesen markiert, ohne aufgeklappt zu werden. */
    SKIPPED;

    public boolean positive() {
        return this != SKIPPED;
    }
}
