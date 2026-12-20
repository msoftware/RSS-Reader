package de.example.reader.fetch;

/** Fehler beim Abruf oder Parsen eines Feeds, mit deutscher Meldung für die Oberfläche. */
public class FetchException extends Exception {

    public FetchException(String message) {
        super(message);
    }

    public FetchException(String message, Throwable cause) {
        super(message, cause);
    }
}
