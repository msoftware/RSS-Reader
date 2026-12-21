package de.example.reader.web.dto;

import java.util.Map;

/**
 * Zustand der KI für die Oberfläche: je Funktion, ob sie eingeschaltet ist und warum sie gerade nicht geht
 * ({@code reason}, als Tooltip an ausgegrauten Knöpfen).
 */
public record AiStatusDto(
        boolean enabled,
        Map<String, Feature> features,
        boolean restartRequired,
        Embeddings embeddings,
        Usage usage) {

    public record Feature(boolean enabled, String reason) {
    }

    public record Embeddings(long done, long total, boolean running, String error) {
    }

    public record Usage(int chatRequests, int dailyChatLimit, int embeddingRequests, long tokensIn, long tokensOut) {
    }
}
