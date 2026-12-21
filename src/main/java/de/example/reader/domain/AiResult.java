package de.example.reader.domain;

import jakarta.persistence.Basic;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;

import java.time.Instant;

/** Gespeichertes Chat-Ergebnis: dieselbe Anfrage (Art, Modell, Eingabe-Hash) kostet nur einmal. */
@Entity
@Table(name = "ai_result")
public class AiResult {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "ai_result_seq")
    @SequenceGenerator(name = "ai_result_seq", sequenceName = "ai_result_seq", allocationSize = 50)
    private Long id;

    @Column(name = "article_id")
    private Long articleId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AiResultKind kind;

    @Column(nullable = false, length = 200)
    private String model;

    @Column(name = "input_hash", nullable = false, length = 64, columnDefinition = "char(64)")
    private String inputHash;

    @Lob
    @Basic(fetch = FetchType.EAGER)
    @Column(nullable = false, columnDefinition = "clob")
    private String content;

    @Column(name = "tokens_in")
    private Integer tokensIn;

    @Column(name = "tokens_out")
    private Integer tokensOut;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected AiResult() {
    }

    public AiResult(Long articleId, AiResultKind kind, String model, String inputHash, String content,
                    Integer tokensIn, Integer tokensOut, Instant createdAt) {
        this.articleId = articleId;
        this.kind = kind;
        this.model = model;
        this.inputHash = inputHash;
        this.content = content;
        this.tokensIn = tokensIn;
        this.tokensOut = tokensOut;
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public Long getArticleId() {
        return articleId;
    }

    public AiResultKind getKind() {
        return kind;
    }

    public String getModel() {
        return model;
    }

    public String getInputHash() {
        return inputHash;
    }

    public String getContent() {
        return content;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
