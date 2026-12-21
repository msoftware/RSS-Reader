package de.example.reader.web.dto;

import de.example.reader.ai.AiFeatures;
import de.example.reader.ai.AiSettings;

/**
 * KI-Einstellungen für die Oberfläche. Die Schlüssel selbst verlassen das Backend nie, nur ob einer
 * gesetzt ist und seine letzten vier Zeichen.
 */
public record AiSettingsDto(
        boolean enabled,
        String chatBaseUrl,
        boolean chatApiKeySet,
        String chatApiKeyHint,
        String chatModel,
        String cheapModel,
        String embeddingBaseUrl,
        boolean embeddingApiKeySet,
        String embeddingApiKeyHint,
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

    public static AiSettingsDto of(AiSettings s) {
        return new AiSettingsDto(s.enabled(), s.chatBaseUrl(), s.chatApiKey() != null, hint(s.chatApiKey()),
                s.chatModel(), s.cheapModel(), s.embeddingBaseUrl(), s.embeddingApiKey() != null,
                hint(s.embeddingApiKey()), s.embeddingModel(), s.embeddingDimensions(), s.referer(), s.appTitle(),
                s.chatTimeoutSeconds(), s.embeddingTimeoutSeconds(), s.dailyChatLimit(), s.language(),
                s.duplicateThreshold(), s.features(), s.authError());
    }

    static String hint(String key) {
        if (key == null) {
            return null;
        }
        return key.length() <= 8 ? "…" : "…" + key.substring(key.length() - 4);
    }
}
