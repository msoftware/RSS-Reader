package de.example.reader.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Das zuletzt trainierte Modell für „Wichtig für dich“ (FA-K.9): logistische Regression auf dem Embedding mit
 * einem Gewicht je Abo. Es gibt genau eine Zeile.
 */
@Entity
@Table(name = "ranking_model")
public class RankingModel {

    public static final int ID = 1;

    @Id
    private Integer id = ID;

    @Column(nullable = false, length = 200)
    private String model;

    @Column(nullable = false)
    private int dimensions;

    @Column(nullable = false, columnDefinition = "varbinary(16384)")
    @Convert(converter = FloatVectorConverter.class)
    private float[] weights;

    /** Gewicht je Abo als JSON-Objekt {@code {"feedId": gewicht}}. */
    @Lob
    @Column(name = "feed_bias", nullable = false, columnDefinition = "clob")
    private String feedBias;

    @Column(nullable = false)
    private double bias;

    @Column(nullable = false)
    private int positives;

    @Column(nullable = false)
    private int negatives;

    @Column(name = "trained_at", nullable = false)
    private Instant trainedAt;

    protected RankingModel() {
    }

    public RankingModel(String model, float[] weights, String feedBias, double bias, int positives, int negatives,
                        Instant trainedAt) {
        update(model, weights, feedBias, bias, positives, negatives, trainedAt);
    }

    public final void update(String model, float[] weights, String feedBias, double bias, int positives,
                             int negatives, Instant trainedAt) {
        this.model = model;
        this.dimensions = weights.length;
        this.weights = weights;
        this.feedBias = feedBias;
        this.bias = bias;
        this.positives = positives;
        this.negatives = negatives;
        this.trainedAt = trainedAt;
    }

    public String getModel() {
        return model;
    }

    public int getDimensions() {
        return dimensions;
    }

    public float[] getWeights() {
        return weights;
    }

    public String getFeedBias() {
        return feedBias;
    }

    public double getBias() {
        return bias;
    }

    public int getPositives() {
        return positives;
    }

    public int getNegatives() {
        return negatives;
    }

    public Instant getTrainedAt() {
        return trainedAt;
    }
}
