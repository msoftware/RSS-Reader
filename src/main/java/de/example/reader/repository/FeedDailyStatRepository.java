package de.example.reader.repository;

import de.example.reader.domain.FeedDailyStat;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface FeedDailyStatRepository extends JpaRepository<FeedDailyStat, FeedDailyStat.Key> {

    /** Erhöht die Zähler eines Tages und legt die Zeile bei Bedarf an. */
    @Modifying
    @Query(nativeQuery = true, value = """
            merge into feed_daily_stat t
            using (values (cast(:feedId as bigint), cast(:day as date), cast(:added as integer),
                           cast(:opened as integer))) s(feed_id, stat_day, added, opened)
            on t.feed_id = s.feed_id and t.stat_day = s.stat_day
            when matched then update set new_articles = t.new_articles + s.added,
                                         opened_articles = t.opened_articles + s.opened
            when not matched then insert (feed_id, stat_day, new_articles, opened_articles)
                                  values (s.feed_id, s.stat_day, s.added, s.opened)""")
    int increment(@Param("feedId") Long feedId, @Param("day") LocalDate day, @Param("added") int added,
                  @Param("opened") int opened);

    /** Summen je Abo ab einem Tag: feedId, neue, geöffnete. */
    @Query("""
            select s.feedId, sum(s.newArticles), sum(s.openedArticles) from FeedDailyStat s
            where s.day >= :from group by s.feedId""")
    List<Object[]> sumByFeedSince(@Param("from") LocalDate from);

    /** Neue Artikel je Tag über alle Abos. */
    @Query("""
            select s.day, sum(s.newArticles) from FeedDailyStat s
            where s.day >= :from group by s.day""")
    List<Object[]> newPerDay(@Param("from") LocalDate from);

    /** Neue Artikel je Tag über die Abos eines Feed-Ordners. */
    @Query("""
            select s.day, sum(s.newArticles) from FeedDailyStat s, Feed f
            where f.id = s.feedId and f.folder.id = :folderId and s.day >= :from group by s.day""")
    List<Object[]> newPerDayInFolder(@Param("from") LocalDate from, @Param("folderId") Long folderId);

    @Modifying
    @Query("delete from FeedDailyStat s where s.day < :before")
    int deleteOlderThan(@Param("before") LocalDate before);
}
