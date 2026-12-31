package de.example.reader.ai;

/**
 * Einstellungen der KI-Erweiterungen (Abschnitt 9). Die Schlüssel sind hier entschlüsselt und
 * verlassen das Backend nie.
 *
 * @param embeddingBaseUrl {@code null} = wie Chat
 * @param embeddingApiKey  {@code null} = wie Chat, mit eigener {@code embeddingBaseUrl} ohne Schlüssel: Der
 *                         Schlüssel des Chats geht nie an einen anderen Anbieter
 * @param cheapModel       {@code null} = wie Chat-Modell
 * @param authError        Meldung nach 401/403; die KI bleibt aus, bis die Einstellungen geändert werden
 */
public record AiSettings(
        boolean enabled,
        String chatBaseUrl,
        String chatApiKey,
        String chatModel,
        String cheapModel,
        String embeddingBaseUrl,
        String embeddingApiKey,
        String embeddingModel,
        int embeddingDimensions,
        String referer,
        String appTitle,
        int chatTimeoutSeconds,
        int embeddingTimeoutSeconds,
        int dailyChatLimit,
        String language,
        double duplicateThreshold,
        AiFeatures features,
        String authError) {

    public static final String DEFAULT_BASE_URL = "https://openrouter.ai/api/v1";
    public static final int DEFAULT_DIMENSIONS = 1024;
    public static final double DEFAULT_DUPLICATE_THRESHOLD = 0.92;

    @Override
    public String toString() {
        // Die Schlüssel erscheinen nie in Logs
        return "AiSettings[enabled=" + enabled + ", chat=" + chatBaseUrl + " " + chatModel
                + ", embedding=" + embeddingBaseUrl + " " + embeddingModel + "]";
    }

    /** Endpunkt für Chat-Aufrufe. */
    public AiEndpoint chatEndpoint() {
        return new AiEndpoint(chatBaseUrl, chatApiKey, referer, appTitle, chatTimeoutSeconds);
    }

    /** Endpunkt für Embeddings; ohne eigene Angaben wie Chat. */
    public AiEndpoint embeddingEndpoint() {
        boolean own = embeddingBaseUrl != null;
        return new AiEndpoint(own ? embeddingBaseUrl : chatBaseUrl,
                own || embeddingApiKey != null ? embeddingApiKey : chatApiKey,
                referer, appTitle, embeddingTimeoutSeconds);
    }

    public String effectiveCheapModel() {
        return cheapModel != null ? cheapModel : chatModel;
    }

    /** Chat-Funktionen sind grundsätzlich möglich (Hauptschalter, Modell, kein Anmeldefehler). */
    public boolean chatReady() {
        return enabled && authError == null && chatModel != null;
    }

    /** Embeddings sind grundsätzlich möglich. */
    public boolean embeddingsReady() {
        return enabled && authError == null && embeddingModel != null && features.embeddings();
    }
}
