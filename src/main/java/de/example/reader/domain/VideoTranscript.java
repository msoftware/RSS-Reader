package de.example.reader.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;

import java.time.Instant;

/** Transkript und Zusammenfassung eines YouTube-Videos; eine Zeile je Artikel. */
@Entity
@Table(name = "video_transcript")
public class VideoTranscript {

    @Id
    @Column(name = "article_id")
    private Long articleId;

    @Column(name = "video_id", nullable = false, length = 20)
    private String videoId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private VideoTranscriptStatus status;

    @Column(length = 20)
    private String language;

    @Lob
    @Column(columnDefinition = "clob")
    private String transcript;

    @Column(length = 500)
    private String error;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "fetched_at", nullable = false)
    private Instant fetchedAt;

    @Column(name = "next_attempt_at")
    private Instant nextAttemptAt;

    @Lob
    @Column(columnDefinition = "clob")
    private String summary;

    @Column(name = "summary_model", length = 200)
    private String summaryModel;

    @Column(name = "summarized_at")
    private Instant summarizedAt;

    @Column(name = "summary_attempts", nullable = false)
    private int summaryAttempts;

    @Column(name = "summary_error", length = 500)
    private String summaryError;

    protected VideoTranscript() {
    }

    public VideoTranscript(Long articleId, String videoId) {
        this.articleId = articleId;
        this.videoId = videoId;
    }

    /** Ergebnis eines Versuchs; {@code nextAttemptAt} = {@code null}, wenn es keinen weiteren gibt. */
    public void recordAttempt(VideoTranscriptStatus status, String language, String transcript, String error,
                              Instant now, Instant nextAttemptAt) {
        this.status = status;
        this.language = language;
        this.transcript = transcript;
        this.error = error == null ? null : error.length() > 500 ? error.substring(0, 500) : error;
        this.attempts++;
        this.fetchedAt = now;
        this.nextAttemptAt = nextAttemptAt;
    }

    public void setSummary(String summary, String model, Instant now) {
        this.summary = summary;
        this.summaryModel = model;
        this.summarizedAt = now;
        this.summaryAttempts++;
        this.summaryError = null;
    }

    /** Fehlgeschlagene Zusammenfassung; nach einigen Versuchen versucht es der Hintergrundjob nicht mehr. */
    public void summaryFailed(String error) {
        this.summaryAttempts++;
        this.summaryError = error == null ? null : error.length() > 500 ? error.substring(0, 500) : error;
    }

    /** Für einen neuen Versuch von Hand. */
    public void resetSummaryAttempts() {
        this.summaryAttempts = 0;
    }

    public Long getArticleId() {
        return articleId;
    }

    public String getVideoId() {
        return videoId;
    }

    public VideoTranscriptStatus getStatus() {
        return status;
    }

    public String getLanguage() {
        return language;
    }

    public String getTranscript() {
        return transcript;
    }

    public String getError() {
        return error;
    }

    public int getAttempts() {
        return attempts;
    }

    public Instant getFetchedAt() {
        return fetchedAt;
    }

    public Instant getNextAttemptAt() {
        return nextAttemptAt;
    }

    public String getSummary() {
        return summary;
    }

    public String getSummaryModel() {
        return summaryModel;
    }

    public Instant getSummarizedAt() {
        return summarizedAt;
    }

    public int getSummaryAttempts() {
        return summaryAttempts;
    }

    public String getSummaryError() {
        return summaryError;
    }
}
