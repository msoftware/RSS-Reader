package de.example.reader.repository;

import de.example.reader.domain.SavedArticle;
import de.example.reader.domain.SavedArticleId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface SavedArticleRepository extends JpaRepository<SavedArticle, SavedArticleId> {

    @Query("select s.id.articleId, s.id.saveFolderId from SavedArticle s where s.id.articleId in :articleIds")
    List<Object[]> findFolderIdsByArticleIds(@Param("articleIds") Collection<Long> articleIds);

    @Query("select s from SavedArticle s where s.id.articleId = :articleId")
    List<SavedArticle> findByArticleId(@Param("articleId") Long articleId);

    @Query("select s.id.saveFolderId, count(s) from SavedArticle s group by s.id.saveFolderId")
    List<Object[]> countBySaveFolder();

    @Modifying
    @Query("delete from SavedArticle s where s.id.saveFolderId = :folderId")
    int deleteByFolderId(@Param("folderId") Long folderId);
}
