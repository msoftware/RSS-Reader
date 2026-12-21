package de.example.reader.domain;

/** Ergebnis des letzten Versuchs, ein Transkript zu holen. */
public enum VideoTranscriptStatus {
    /** Transkript liegt vor */
    OK,
    /** Das Video hat (noch) keine Untertitel; automatische Untertitel entstehen oft erst nach dem Hochladen */
    MISSING,
    /** Das Werkzeug ist fehlgeschlagen */
    FAILED
}
