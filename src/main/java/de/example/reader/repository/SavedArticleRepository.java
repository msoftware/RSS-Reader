package de.example.reader.repository;

import de.example.reader.domain.SavedArticle;
import de.example.reader.domain.SavedArticleId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface SavedArticleRepository extends JpaRepository<SavedArticle, SavedArticleId> {

    /** Artikel je Speicherordner, zuletzt gespeicherte zuerst (Ordnervorschläge, FA-K.7). */
    @Query("select s.id.saveFolderId, s.id.articleId from SavedArticle s order by s.savedAt desc")
    List<Object[]> findAllFolderArticlePairs();

    @Query("select s.id.articleId, s.id.saveFolderId from SavedArticle s where s.id.articleId in :articleIds")
    List<Object[]> findFolderIdsByArticleIds(@Param("articleIds") Collection<Long> articleIds);

    @Query("select s from SavedArticle s where s.id.articleId = :articleId")
    List<SavedArticle> findByArticleId(@Param("articleId") Long articleId);

    @Query("select s.id.saveFolderId, count(s) from SavedArticle s group by s.id.saveFolderId")
    List<Object[]> countBySaveFolder();

    /** Legt Artikel in einen Speicherordner, sofern sie dort noch nicht liegen (Regel-Aktion SAVE). */
    @Modifying
    @Query(nativeQuery = true, value = """
            insert into saved_article (save_folder_id, article_id, saved_at)
            select :folderId, a.id, :now from article a
            where a.id in (:ids)
              and not exists (select 1 from saved_article s where s.save_folder_id = :folderId and s.article_id = a.id)""")
    int saveAll(@Param("folderId") Long folderId, @Param("ids") Collection<Long> ids, @Param("now") Instant now);

    @Modifying
    @Query("delete from SavedArticle s where s.id.saveFolderId = :folderId")
    int deleteByFolderId(@Param("folderId") Long folderId);
}
