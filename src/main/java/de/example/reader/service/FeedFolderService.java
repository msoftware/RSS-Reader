package de.example.reader.service;

import de.example.reader.domain.FeedFolder;
import de.example.reader.domain.RuleScope;
import de.example.reader.fetch.TextUtils;
import de.example.reader.repository.FeedFolderRepository;
import de.example.reader.repository.FeedRepository;
import de.example.reader.repository.RuleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

/** Feed-Ordner verwalten (FA-1.5). */
@Service
public class FeedFolderService {

    private final FeedFolderRepository folders;
    private final FeedRepository feeds;
    private final RuleRepository rules;

    public FeedFolderService(FeedFolderRepository folders, FeedRepository feeds, RuleRepository rules) {
        this.folders = folders;
        this.feeds = feeds;
        this.rules = rules;
    }

    @Transactional(readOnly = true)
    public List<FeedFolder> list() {
        return folders.findAllByOrderByPositionAscNameAsc();
    }

    @Transactional(readOnly = true)
    public FeedFolder get(Long id) {
        return folders.findById(id).orElseThrow(() -> ApiException.notFound("Feed-Ordner nicht gefunden."));
    }

    @Transactional
    public FeedFolder create(String name) {
        String clean = validName(name);
        if (folders.findByNameIgnoreCase(clean).isPresent()) {
            throw ApiException.conflict("Ein Feed-Ordner mit diesem Namen existiert bereits.");
        }
        return folders.save(new FeedFolder(clean, folders.maxPosition() + 1));
    }

    /** Liefert einen vorhandenen Ordner gleichen Namens oder legt ihn an (OPML-Import). */
    @Transactional
    public FeedFolder findOrCreate(String name) {
        String clean = validName(name);
        return folders.findByNameIgnoreCase(clean)
                .orElseGet(() -> folders.save(new FeedFolder(clean, folders.maxPosition() + 1)));
    }

    @Transactional
    public FeedFolder rename(Long id, String name) {
        FeedFolder folder = get(id);
        String clean = validName(name);
        folders.findByNameIgnoreCase(clean).filter(other -> !other.getId().equals(id)).ifPresent(other -> {
            throw ApiException.conflict("Ein Feed-Ordner mit diesem Namen existiert bereits.");
        });
        folder.setName(clean);
        return folder;
    }

    /** Löscht den Ordner; seine Abos wandern nach „Ohne Ordner“. */
    @Transactional
    public void delete(Long id) {
        FeedFolder folder = get(id);
        feeds.clearFolder(id);
        // Regeln nur für diesen Ordner entfallen
        rules.deleteByScope(RuleScope.FOLDER, id);
        folders.delete(folder);
    }

    @Transactional
    public void reorder(List<Long> ids) {
        List<FeedFolder> found = folders.findAllById(ids);
        if (found.size() != new HashSet<>(ids).size()) {
            throw ApiException.notFound("Mindestens ein Feed-Ordner wurde nicht gefunden.");
        }
        Map<Long, FeedFolder> byId = new HashMap<>();
        found.forEach(f -> byId.put(f.getId(), f));
        int position = 0;
        for (Long id : ids) {
            byId.get(id).setPosition(position++);
        }
    }

    static String validName(String name) {
        String clean = TextUtils.blankToNull(name);
        if (clean == null) {
            throw ApiException.badRequest("Bitte einen Namen angeben.");
        }
        if (clean.length() > 100) {
            throw ApiException.badRequest("Der Name darf höchstens 100 Zeichen lang sein.");
        }
        return clean;
    }
}
