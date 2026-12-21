package de.example.reader.web.dto;

import java.time.Instant;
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
        Usage usage,
        /* Ausgabesprache als ISO-Code, wenn bekannt: „Übersetzen“ erscheint bei anderen Sprachen (FA-K.12) */
        String outputLanguage,
        Ranking ranking) {

    public record Feature(boolean enabled, String reason) {
    }

    public record Embeddings(long done, long total, boolean running, String error) {
    }

    /** Lesesignale und Modell für „Wichtig für dich“ (FA-K.9). */
    public record Ranking(int positives, int negatives, int minPositives, Instant trainedAt) {
    }

    public record Usage(int chatRequests, int dailyChatLimit, int embeddingRequests, long tokensIn, long tokensOut) {
    }
}
