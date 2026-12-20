package de.example.reader.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "notification_log")
public class NotificationLog {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "notification_log_seq")
    @SequenceGenerator(name = "notification_log_seq", sequenceName = "notification_log_seq", allocationSize = 50)
    private Long id;

    @Column(name = "rule_id")
    private Long ruleId;

    @Column(name = "article_id")
    private Long articleId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private NotificationStatus status;

    @Column(nullable = false)
    private int priority;

    @Column(length = 500)
    private String error;

    protected NotificationLog() {
    }

    public NotificationLog(Long ruleId, Long articleId, Instant createdAt, NotificationStatus status, int priority) {
        this.ruleId = ruleId;
        this.articleId = articleId;
        this.createdAt = createdAt;
        this.status = status;
        this.priority = priority;
    }

    public Long getId() {
        return id;
    }

    public Long getRuleId() {
        return ruleId;
    }

    public Long getArticleId() {
        return articleId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public NotificationStatus getStatus() {
        return status;
    }

    public void setStatus(NotificationStatus status) {
        this.status = status;
    }

    public int getPriority() {
        return priority;
    }

    public String getError() {
        return error;
    }

    public void setError(String error) {
        this.error = error;
    }
}
