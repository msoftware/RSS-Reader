package de.example.reader.repository;

import de.example.reader.domain.VideoTranscript;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

public interface VideoTranscriptRepository extends JpaRepository<VideoTranscript, Long> {

    /** Neue Videos ohne Transkript-Versuch: Artikel mit Video-Link, veröffentlicht nach {@code since}. */
    @Query("""
            select a.id, a.link from Article a
            where a.videoDurationSeconds is not null and a.link is not null and a.publishedAt >= :since
            and a.hidden = false
            and (lower(a.link) like '%youtube.com/%' or lower(a.link) like '%youtu.be/%')
            and not exists (select 1 from VideoTranscript t where t.articleId = a.id)
            order by a.publishedAt desc, a.id desc""")
    List<Object[]> findNewVideos(@Param("since") Instant since, Limit limit);

    /** Fehlgeschlagene oder fehlende Transkripte, deren nächster Versuch fällig ist. */
    @Query("""
            select t from VideoTranscript t
            where t.status <> de.example.reader.domain.VideoTranscriptStatus.OK
            and t.nextAttemptAt is not null and t.nextAttemptAt <= :now
            order by t.nextAttemptAt""")
    List<VideoTranscript> findDueRetries(@Param("now") Instant now, Limit limit);

    /** Transkripte ohne Zusammenfassung, älteste zuerst. */
    @Query("""
            select t from VideoTranscript t
            where t.status = de.example.reader.domain.VideoTranscriptStatus.OK and t.summary is null
            and t.summaryAttempts < :maxAttempts
            order by t.fetchedAt""")
    List<VideoTranscript> findUnsummarized(@Param("maxAttempts") int maxAttempts, Limit limit);

    /** Zusammenfassungen je Artikel, für Listen. */
    @Query("""
            select t.articleId, t.summary from VideoTranscript t
            where t.articleId in :ids and t.summary is not null""")
    List<Object[]> findSummaries(@Param("ids") Collection<Long> ids);
}
