package de.example.reader.repository;

import de.example.reader.domain.NotificationLog;
import de.example.reader.domain.NotificationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface NotificationLogRepository extends JpaRepository<NotificationLog, Long> {

    @Query("""
            select count(n) from NotificationLog n
            where n.ruleId = :ruleId and n.status = de.example.reader.domain.NotificationStatus.SENT
              and n.createdAt > :since""")
    long countSentSince(@Param("ruleId") Long ruleId, @Param("since") Instant since);

    List<NotificationLog> findByStatusOrderByIdAsc(NotificationStatus status);

    @Modifying
    @Query("delete from NotificationLog n where n.createdAt < :before")
    int deleteOlderThan(@Param("before") Instant before);
}
