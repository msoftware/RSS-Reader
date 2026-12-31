package de.example.reader.ai;

/**
 * Body von {@code PUT /api/ai/settings}. Für die Schlüssel gilt: {@code null} = unverändert,
 * leer = löschen. Fehlende Felder bekommen den Standardwert.
 */
public record AiSettingsUpdate(
        Boolean enabled,
        String chatBaseUrl,
        String chatApiKey,
        String chatModel,
        String cheapModel,
        String embeddingBaseUrl,
        String embeddingApiKey,
        String embeddingModel,
        Integer embeddingDimensions,
        String referer,
        String appTitle,
        Integer chatTimeoutSeconds,
        Integer embeddingTimeoutSeconds,
        Integer dailyChatLimit,
        String language,
        Double duplicateThreshold,
        AiFeatures features) {

    @Override
    public String toString() {
        // Spring loggt Request-Bodys bei DEBUG; die Schlüssel erscheinen nie in Logs
        return "AiSettingsUpdate[enabled=" + enabled + ", chat=" + chatBaseUrl + " " + chatModel
                + ", embedding=" + embeddingBaseUrl + " " + embeddingModel + "]";
    }
}
