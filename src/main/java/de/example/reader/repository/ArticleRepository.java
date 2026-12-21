package de.example.reader.repository;

import de.example.reader.domain.Article;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface ArticleRepository extends JpaRepository<Article, Long>, ArticleListRepository {

    @Query("select a from Article a where a.feed.id = :feedId and a.guidHash in :hashes")
    List<Article> findByFeedAndGuidHashes(@Param("feedId") Long feedId, @Param("hashes") Collection<String> hashes);

    @Query("select a from Article a left join fetch a.feed where a.id in :ids")
    List<Article> findAllWithFeed(@Param("ids") Collection<Long> ids);

    /** Ungelesene Artikel einer Ansicht für den Digest (FA-K.8), neueste zuerst. */
    @Query("""
            select a from Article a join fetch a.feed f
            where a.read = false and a.hidden = false and a.publishedAt >= :since
              and (:feedId is null or f.id = :feedId) and (:folderId is null or f.folder.id = :folderId)
            order by a.publishedAt desc, a.id desc
            """)
    List<Article> findDigestCandidates(@Param("since") Instant since, @Param("feedId") Long feedId,
                                       @Param("folderId") Long folderId, Pageable page);


    @Query("""
            select a.feed.id, count(a) from Article a
            where a.read = false and a.hidden = false and a.feed is not null group by a.feed.id""")
    List<Object[]> countUnreadByFeed();

    @Query("select count(a) from Article a where a.starred = true")
    long countStarred();

    /** Artikel eines Abos, die beim Abbestellen gelöscht werden: ohne Stern und ohne Speicherordner. */
    @Query("""
            select a.id from Article a where a.feed.id = :feedId and a.starred = false
            and not exists (select 1 from SavedArticle s where s.article = a)""")
    List<Long> findDeletableIdsOfFeed(@Param("feedId") Long feedId);

    @Query("""
            select a from Article a where a.feed.id = :feedId and (a.starred = true
            or exists (select 1 from SavedArticle s where s.article = a))""")
    List<Article> findKeptArticlesOfFeed(@Param("feedId") Long feedId);

    /**
     * Kandidaten für die Aufbewahrungsregel (Abschnitt 3). Die neuesten {@code keep} Artikel je Abo
     * bleiben erhalten, weil sie meist noch im Feed stehen und sonst beim nächsten Abruf erneut als
     * ungelesen auftauchen würden (siehe docs/DECISIONS.md).
     */
    @Query(nativeQuery = true, value = """
            select a.id from article a
            where a.read = true and a.starred = false and a.origin = 'FEED'
              and a.published_at < :cutoff and a.fetched_at < :cutoff
              and not exists (select 1 from saved_article s where s.article_id = a.id)
              and a.id not in (
                select r.id from (
                  select id, row_number() over (partition by feed_id order by published_at desc, id desc) as rn
                  from article where feed_id is not null) r
                where r.rn <= :keep)""")
    List<Long> findExpiredIds(@Param("cutoff") Instant cutoff, @Param("keep") int keep);

    @Modifying
    @Query("delete from Article a where a.id in :ids")
    int deleteByIds(@Param("ids") Collection<Long> ids);

    @Modifying
    @Query("update Article a set a.read = true, a.readAt = :now where a.id in :ids and a.read = false")
    int markReadByIds(@Param("ids") Collection<Long> ids, @Param("now") Instant now);

    @Modifying
    @Query("update Article a set a.feedTitleSnapshot = :title where a.feed.id = :feedId")
    int updateFeedTitleSnapshot(@Param("feedId") Long feedId, @Param("title") String title);

    @Modifying
    @Query("update Article a set a.starred = true, a.starredAt = :now where a.id in :ids and a.starred = false")
    int starByIds(@Param("ids") Collection<Long> ids, @Param("now") Instant now);

    @Modifying
    @Query("update Article a set a.hidden = true, a.hiddenByRuleId = :ruleId where a.id in :ids and a.hidden = false")
    int hideByIds(@Param("ids") Collection<Long> ids, @Param("ruleId") Long ruleId);

    /** Neueste Artikel für „Regel testen“ (FA-E.2.6). */
    @Query("select a from Article a left join fetch a.feed order by a.publishedAt desc, a.id desc")
    List<Article> findLatest(Limit limit);

    /** Alle Artikel in Blöcken nach ID für „Auf vorhandene anwenden“ (FA-E.2.6). */
    @Query("select a from Article a left join fetch a.feed where a.id > :after order by a.id")
    List<Article> findBatchAfter(@Param("after") long after, Limit limit);

    @Query("select a.id from Article a where a.feed.id = :feedId")
    List<Long> findIdsByFeed(@Param("feedId") Long feedId);

    /** Neueste Artikel eines Abos, z. B. für die Vorschau der Feed-Einstellungen (FA-E.6.4). */
    @Query("select a from Article a where a.feed.id = :feedId order by a.publishedAt desc, a.id desc")
    List<Article> findLatestByFeed(@Param("feedId") Long feedId, Limit limit);

    /** IDs und Links eines Abos, neueste zuerst, für „Auf vorhandene anwenden“ (FA-E.6.4). */
    @Query("select a.id, a.link from Article a where a.feed.id = :feedId order by a.publishedAt desc, a.id desc")
    List<Object[]> findIdsAndLinksByFeed(@Param("feedId") Long feedId);

    @Query("select a from Article a where a.id in :ids")
    List<Article> findAllByIdIn(@Param("ids") Collection<Long> ids);

    @Query("select a.guidHash from Article a where a.feed.id = :feedId and a.guidHash in :hashes")
    List<String> findExistingGuidHashes(@Param("feedId") Long feedId, @Param("hashes") Collection<String> hashes);

    /** Gespeicherte Seite mit dieser URL (FA-E.4.3). */
    @Query("select a from Article a where a.origin = de.example.reader.domain.ArticleOrigin.PAGE and a.guidHash = :hash")
    List<Article> findPagesByGuidHash(@Param("hash") String hash);

    @Query("""
            select count(a) from Article a
            where a.origin = de.example.reader.domain.ArticleOrigin.PAGE and a.read = false""")
    long countUnreadPages();

    /** Noch nicht als geöffnet gezählte Artikel (FA-E.8.3). */
    @Query("select a from Article a left join fetch a.feed where a.id in :ids and a.openedAt is null")
    List<Article> findNotOpened(@Param("ids") Collection<Long> ids);

    /** Veröffentlichungsdatum des neuesten Artikels je Abo (FA-E.8.1). */
    @Query("select a.feed.id, max(a.publishedAt) from Article a where a.feed is not null group by a.feed.id")
    List<Object[]> findLatestPublishedByFeed();

    /** Artikel mit Stern oder in einem Speicherordner je Abo (FA-E.8.1). */
    @Query("""
            select a.feed.id, count(a) from Article a where a.feed is not null
            and (a.starred = true or exists (select 1 from SavedArticle s where s.article = a))
            group by a.feed.id""")
    List<Object[]> countKeptByFeed();

    /** Artikel mit Stern, in einem Speicherordner oder als Seite gespeichert: Grundlage für Fragen (FA-K.10). */
    @Query("""
            select a.id from Article a
            where a.starred = true or a.origin = de.example.reader.domain.ArticleOrigin.PAGE
            or exists (select 1 from SavedArticle s where s.article = a)""")
    List<Long> findKeptIds();
}
