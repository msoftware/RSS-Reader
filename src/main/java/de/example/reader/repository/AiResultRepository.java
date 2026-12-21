package de.example.reader.repository;

import de.example.reader.domain.AiResult;
import de.example.reader.domain.AiResultKind;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

import java.util.Optional;

public interface AiResultRepository extends JpaRepository<AiResult, Long> {

    Optional<AiResult> findFirstByKindAndModelAndInputHashOrderByIdDesc(AiResultKind kind, String model, String inputHash);

    List<AiResult> findByKindAndModelAndInputHashIn(AiResultKind kind, String model, Collection<String> inputHashes);

    /** Ergebnisse ohne Artikel (Digest) verschwinden nicht mit einem Artikel und werden nach Alter gelöscht. */
    @Modifying
    @Query("delete from AiResult r where r.articleId is null and r.createdAt < :before")
    int deleteUnattachedOlderThan(@Param("before") Instant before);
}
