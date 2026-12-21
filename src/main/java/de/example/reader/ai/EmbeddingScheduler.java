package de.example.reader.ai;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Startet die Embedding-Berechnung regelmäßig; ohne Einstellungen tut ein Durchlauf nichts. */
@Component
@ConditionalOnProperty(name = "reader.ai.scheduler-enabled", havingValue = "true", matchIfMissing = true)
public class EmbeddingScheduler {

    private final EmbeddingService embeddings;

    public EmbeddingScheduler(EmbeddingService embeddings) {
        this.embeddings = embeddings;
    }

    @Scheduled(initialDelayString = "${reader.ai.initial-delay:20s}", fixedDelayString = "${reader.ai.embedding-interval:30s}")
    public void run() {
        embeddings.runOnce();
    }
}
