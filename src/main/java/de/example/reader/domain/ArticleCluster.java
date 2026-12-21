package de.example.reader.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;

import java.time.Instant;

/** Dieselbe Meldung aus mehreren Abos (FA-K.4). Der Leitartikel ist der älteste. */
@Entity
@Table(name = "article_cluster")
public class ArticleCluster {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "article_cluster_seq")
    @SequenceGenerator(name = "article_cluster_seq", sequenceName = "article_cluster_seq", allocationSize = 50)
    private Long id;

    @Column(name = "lead_article_id", nullable = false)
    private Long leadArticleId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected ArticleCluster() {
    }

    public ArticleCluster(Long leadArticleId, Instant createdAt) {
        this.leadArticleId = leadArticleId;
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public Long getLeadArticleId() {
        return leadArticleId;
    }

    public void setLeadArticleId(Long leadArticleId) {
        this.leadArticleId = leadArticleId;
    }
}
