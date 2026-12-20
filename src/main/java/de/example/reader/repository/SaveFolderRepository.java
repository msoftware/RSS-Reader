package de.example.reader.repository;

import de.example.reader.domain.SaveFolder;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface SaveFolderRepository extends JpaRepository<SaveFolder, Long> {

    List<SaveFolder> findAllByOrderByPositionAscNameAsc();

    Optional<SaveFolder> findByNameIgnoreCase(String name);

    @Query("select coalesce(max(f.position), -1) from SaveFolder f")
    int maxPosition();
}
