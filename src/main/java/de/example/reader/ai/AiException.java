package de.example.reader.ai;

import java.time.Duration;

/** Fehler beim Aufruf des KI-Anbieters, mit deutscher Meldung ohne API-Schlüssel. */
public class AiException extends RuntimeException {

    public enum Reason {
        /** 401/403: Schlüssel falsch oder ohne Berechtigung. */
        AUTH,
        /** 429 oder 5xx: später erneut versuchen. */
        RETRYABLE,
        TIMEOUT,
        NETWORK,
        /** Antwort passt nicht zum erwarteten Format. */
        INVALID_RESPONSE,
        /** Tageslimit erreicht, Funktion aus oder nicht eingerichtet. */
        UNAVAILABLE,
        OTHER
    }

    private final Reason reason;
    private final transient Duration retryAfter;

    public AiException(Reason reason, String message) {
        this(reason, message, null);
    }

    public AiException(Reason reason, String message, Duration retryAfter) {
        super(message);
        this.reason = reason;
        this.retryAfter = retryAfter;
    }

    public Reason getReason() {
        return reason;
    }

    public Duration getRetryAfter() {
        return retryAfter;
    }
}
