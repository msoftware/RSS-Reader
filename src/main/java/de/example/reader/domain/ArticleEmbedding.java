package de.example.reader.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Vektor eines Artikels (FA-K.2), normiert auf Länge 1. Quelle für den Vektorindex, die einen Neuaufbau
 * des Index übersteht. Die Abbildung in den Index steht in {@code VectorMappingConfigurer}, weil die
 * Dimension erst beim Start aus den Einstellungen kommt.
 */
@Entity
@Table(name = "article_embedding")
public class ArticleEmbedding {

    @Id
    @Column(name = "article_id")
    private Long articleId;

    @Column(name = "feed_id")
    private Long feedId;

    @Column(name = "published_at", nullable = false)
    private Instant publishedAt;

    @Column(nullable = false, length = 200)
    private String model;

    @Column(nullable = false)
    private int dimensions;

    @Column(nullable = false, columnDefinition = "varbinary(16384)")
    @Convert(converter = FloatVectorConverter.class)
    private float[] vector;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected ArticleEmbedding() {
    }

    public ArticleEmbedding(Long articleId, Long feedId, Instant publishedAt, String model, float[] vector,
                            Instant createdAt) {
        this.articleId = articleId;
        this.feedId = feedId;
        this.publishedAt = publishedAt;
        this.model = model;
        this.dimensions = vector.length;
        this.vector = vector;
        this.createdAt = createdAt;
    }

    /** Ersetzt den Vektor, z. B. nach einem Modellwechsel. */
    public void replace(Long feedId, Instant publishedAt, String model, float[] vector, Instant now) {
        this.feedId = feedId;
        this.publishedAt = publishedAt;
        this.model = model;
        this.dimensions = vector.length;
        this.vector = vector;
        this.createdAt = now;
    }

    public Long getArticleId() {
        return articleId;
    }

    public Long getFeedId() {
        return feedId;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }

    public String getModel() {
        return model;
    }

    public int getDimensions() {
        return dimensions;
    }

    public float[] getVector() {
        return vector;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
