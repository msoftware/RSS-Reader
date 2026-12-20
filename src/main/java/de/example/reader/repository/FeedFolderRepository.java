package de.example.reader.repository;

import de.example.reader.domain.FeedFolder;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface FeedFolderRepository extends JpaRepository<FeedFolder, Long> {

    List<FeedFolder> findAllByOrderByPositionAscNameAsc();

    Optional<FeedFolder> findByNameIgnoreCase(String name);

    @Query("select coalesce(max(f.position), -1) from FeedFolder f")
    int maxPosition();
}
