package de.example.reader.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.io.Serializable;
import java.util.Objects;

/** Zusammengesetzter Primärschlüssel von {@link SavedArticle}. */
@Embeddable
public class SavedArticleId implements Serializable {

    @Column(name = "save_folder_id")
    private Long saveFolderId;

    @Column(name = "article_id")
    private Long articleId;

    protected SavedArticleId() {
    }

    public SavedArticleId(Long saveFolderId, Long articleId) {
        this.saveFolderId = saveFolderId;
        this.articleId = articleId;
    }

    public Long getSaveFolderId() {
        return saveFolderId;
    }

    public Long getArticleId() {
        return articleId;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof SavedArticleId other
                && Objects.equals(saveFolderId, other.saveFolderId)
                && Objects.equals(articleId, other.articleId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(saveFolderId, articleId);
    }
}
