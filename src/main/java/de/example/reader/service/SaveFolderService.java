package de.example.reader.service;

import de.example.reader.domain.SaveFolder;
import de.example.reader.repository.SaveFolderRepository;
import de.example.reader.repository.SavedArticleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Speicherordner verwalten (FA-6.1). */
@Service
public class SaveFolderService {

    private final SaveFolderRepository folders;
    private final SavedArticleRepository savedArticles;
    private final Clock clock;

    public SaveFolderService(SaveFolderRepository folders, SavedArticleRepository savedArticles, Clock clock) {
        this.folders = folders;
        this.savedArticles = savedArticles;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<SaveFolder> list() {
        return folders.findAllByOrderByPositionAscNameAsc();
    }

    @Transactional(readOnly = true)
    public Map<Long, Long> articleCounts() {
        Map<Long, Long> result = new HashMap<>();
        for (Object[] row : savedArticles.countBySaveFolder()) {
            result.put((Long) row[0], (Long) row[1]);
        }
        return result;
    }

    @Transactional(readOnly = true)
    public SaveFolder get(Long id) {
        return folders.findById(id).orElseThrow(() -> ApiException.notFound("Speicherordner nicht gefunden."));
    }

    @Transactional
    public SaveFolder create(String name) {
        String clean = FeedFolderService.validName(name);
        if (folders.findByNameIgnoreCase(clean).isPresent()) {
            throw ApiException.conflict("Ein Speicherordner mit diesem Namen existiert bereits.");
        }
        return folders.save(new SaveFolder(clean, folders.maxPosition() + 1, clock.instant()));
    }

    @Transactional
    public SaveFolder rename(Long id, String name) {
        SaveFolder folder = get(id);
        String clean = FeedFolderService.validName(name);
        folders.findByNameIgnoreCase(clean).filter(other -> !other.getId().equals(id)).ifPresent(other -> {
            throw ApiException.conflict("Ein Speicherordner mit diesem Namen existiert bereits.");
        });
        folder.setName(clean);
        return folder;
    }

    /** Entfernt nur die Zuordnungen; die Artikel selbst bleiben bestehen. */
    @Transactional
    public void delete(Long id) {
        SaveFolder folder = get(id);
        savedArticles.deleteByFolderId(id);
        folders.delete(folder);
    }
}
