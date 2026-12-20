package de.example.reader.domain;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;

import java.time.Instant;

/** Zuordnung eines Artikels zu einem Speicherordner (n:m). */
@Entity
@Table(name = "saved_article")
public class SavedArticle {

    @EmbeddedId
    private SavedArticleId id;

    @MapsId("saveFolderId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "save_folder_id")
    private SaveFolder saveFolder;

    @MapsId("articleId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "article_id")
    private Article article;

    @Column(name = "saved_at", nullable = false)
    private Instant savedAt;

    protected SavedArticle() {
    }

    public SavedArticle(SaveFolder saveFolder, Article article, Instant savedAt) {
        this.id = new SavedArticleId(saveFolder.getId(), article.getId());
        this.saveFolder = saveFolder;
        this.article = article;
        this.savedAt = savedAt;
    }

    public SavedArticleId getId() {
        return id;
    }

    public SaveFolder getSaveFolder() {
        return saveFolder;
    }

    public Article getArticle() {
        return article;
    }

    public Instant getSavedAt() {
        return savedAt;
    }
}
