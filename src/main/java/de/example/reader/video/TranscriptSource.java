package de.example.reader.video;

import java.util.Optional;

/** Liefert das Transkript eines YouTube-Videos. */
public interface TranscriptSource {

    /** Transkript; {@code language} ist der Sprachcode der Untertitelspur. */
    record Transcript(String language, String text) {
    }

    /** Fehler beim Holen; {@code message} ist für die Anzeige gedacht. */
    class TranscriptException extends Exception {
        public TranscriptException(String message) {
            super(message);
        }
    }

    /**
     * Transkript zum Video; leer, wenn das Video (noch) keine Untertitel hat.
     *
     * @throws TranscriptException wenn das Werkzeug fehlschlägt
     */
    Optional<Transcript> fetch(String videoId) throws TranscriptException;

    /** {@code null}, wenn Transkripte geholt werden können, sonst der Grund. */
    String unavailableReason();
}
