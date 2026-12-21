package de.example.reader.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDate;

/** KI-Verbrauch eines Tages (lokale Zeitzone): Tageslimit und Anzeige. */
@Entity
@Table(name = "ai_usage")
public class AiUsage {

    @Id
    @Column(name = "usage_day")
    private LocalDate day;

    @Column(name = "chat_requests", nullable = false)
    private int chatRequests;

    @Column(name = "embedding_requests", nullable = false)
    private int embeddingRequests;

    @Column(name = "tokens_in", nullable = false)
    private long tokensIn;

    @Column(name = "tokens_out", nullable = false)
    private long tokensOut;

    protected AiUsage() {
    }

    public AiUsage(LocalDate day) {
        this.day = day;
    }

    public LocalDate getDay() {
        return day;
    }

    public int getChatRequests() {
        return chatRequests;
    }

    public int getEmbeddingRequests() {
        return embeddingRequests;
    }

    public long getTokensIn() {
        return tokensIn;
    }

    public long getTokensOut() {
        return tokensOut;
    }
}
