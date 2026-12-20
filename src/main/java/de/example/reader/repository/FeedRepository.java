package de.example.reader.repository;

import de.example.reader.domain.Feed;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface FeedRepository extends JpaRepository<Feed, Long> {

    Optional<Feed> findByFeedUrl(String feedUrl);

    boolean existsByFeedUrl(String feedUrl);

    @Query("select f from Feed f left join fetch f.folder order by f.position, lower(coalesce(f.customTitle, f.title, f.feedUrl))")
    List<Feed> findAllOrdered();

    @Query("select f.id from Feed f where f.folder.id = :folderId")
    List<Long> findIdsByFolderId(@Param("folderId") Long folderId);

    @Query("select coalesce(max(f.position), -1) from Feed f")
    int maxPosition();

    @Modifying
    @Query("update Feed f set f.folder = null where f.folder.id = :folderId")
    int clearFolder(@Param("folderId") Long folderId);
}
