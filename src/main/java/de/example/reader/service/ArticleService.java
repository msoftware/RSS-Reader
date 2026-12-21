package de.example.reader.service;

import de.example.reader.ai.AiSettings;
import de.example.reader.ai.AiSettingsService;
import de.example.reader.ai.ClusterService;
import de.example.reader.ai.SignalService;
import de.example.reader.domain.Article;
import de.example.reader.domain.ReadingSignalType;
import de.example.reader.domain.SaveFolder;
import de.example.reader.domain.SavedArticle;
import de.example.reader.domain.SavedArticleId;
import de.example.reader.repository.ArticleFilter;
import de.example.reader.repository.ArticleRepository;
import de.example.reader.repository.ArticleRow;
import de.example.reader.repository.SaveFolderRepository;
import de.example.reader.repository.SavedArticleRepository;
import de.example.reader.search.IndexSyncService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Artikellisten, Lesestatus, Stern und Speicherordner (FA-3, FA-4, FA-5, FA-6). */
@Service
public class ArticleService {

    public static final int DEFAULT_PAGE_SIZE = 50;
    public static final int MAX_PAGE_SIZE = 200;
    public static final int MAX_MARK_IDS = 1000;

    private final ArticleRepository articles;
    private final SavedArticleRepository savedArticles;
    private final SaveFolderRepository saveFolders;
    private final IndexSyncService indexSync;
    private final ClusterService clusters;
    private final AiSettingsService aiSettings;
    private final SignalService signals;
    private final Clock clock;

    public ArticleService(ArticleRepository articles, SavedArticleRepository savedArticles,
                          SaveFolderRepository saveFolders, IndexSyncService indexSync, ClusterService clusters,
                          AiSettingsService aiSettings, SignalService signals, Clock clock) {
        this.articles = articles;
        this.savedArticles = savedArticles;
        this.saveFolders = saveFolders;
        this.indexSync = indexSync;
        this.clusters = clusters;
        this.aiSettings = aiSettings;
        this.signals = signals;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public ArticlePage list(ArticleQuery query) {
        int size = query.size() == null ? DEFAULT_PAGE_SIZE : query.size();
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw ApiException.badRequest("size muss zwischen 1 und " + MAX_PAGE_SIZE + " liegen.");
        }
        String sort = query.sort() == null ? "newest" : query.sort();
        if (!sort.equals("newest") && !sort.equals("oldest") && !sort.equals("relevance")) {
            throw ApiException.badRequest("sort muss newest, oldest oder relevance sein.");
        }
        boolean relevance = sort.equals("relevance");
        boolean pages = false;
        if (query.origin() != null) {
            if (!query.origin().equals("PAGE")) {
                throw ApiException.badRequest("origin kann nur PAGE sein.");
            }
            pages = true;
        }
        if (relevance && (query.saveFolderId() != null || query.starred() || pages)) {
            throw ApiException.badRequest("„Wichtig für dich“ gibt es nur für Alle Artikel, Feed-Ordner und Abos.");
        }
        Cursor cursor = Cursor.decode(query.cursor());
        if (cursor != null && (cursor.score() != null) != relevance) {
            throw ApiException.badRequest("Ungültiger Cursor.");
        }
        ArticleFilter filter = new ArticleFilter(query.feedId(), query.feedFolderId(), query.saveFolderId(),
                query.starred(), pages, query.unreadOnly(), sort.equals("oldest"), query.includeHidden(),
                duplicatesActive(), relevance, cursor == null ? null : cursor.score(),
                cursor == null ? null : cursor.key(), cursor == null ? null : cursor.id(), size + 1);
        List<ArticleRow> rows = new ArrayList<>(articles.findRows(filter));
        String next = null;
        if (rows.size() > size) {
            rows = new ArrayList<>(rows.subList(0, size));
            ArticleRow last = rows.getLast();
            next = (relevance
                    ? Cursor.ofScore(last.rankScore() == null ? -1.0 : last.rankScore(), last.id())
                    : new Cursor(last.sortKey(), last.id())).encode();
        }
        List<Long> ids = rows.stream().map(ArticleRow::id).toList();
        return new ArticlePage(rows, saveFolderIdsOf(ids), duplicatesActive() ? clusters.clustersOf(ids) : Map.of(), next);
    }

    /** Dubletten werden gebündelt, solange die Funktion eingeschaltet ist (FA-K.4). */
    private boolean duplicatesActive() {
        AiSettings s = aiSettings.get();
        return s.enabled() && s.features().duplicates();
    }

    /** Cluster eines einzelnen Artikels, falls die Dubletten-Funktion an ist. */
    @Transactional(readOnly = true)
    public ClusterService.ClusterInfo clusterOf(Long id) {
        return duplicatesActive() ? clusters.clustersOf(List.of(id)).get(id) : null;
    }

    @Transactional(readOnly = true)
    public ArticleDetail get(Long id) {
        Article article = articles.findAllWithFeed(List.of(id)).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("Artikel nicht gefunden."));
        return new ArticleDetail(article, saveFolderIdsOf(List.of(id)).getOrDefault(id, List.of()));
    }

    /** Setzt den Lesestatus (FA-4.4, FA-4.5). Liefert die Anzahl geänderter Artikel. */
    @Transactional
    public int markRead(Collection<Long> ids, boolean read) {
        if (ids.isEmpty()) {
            return 0;
        }
        if (ids.size() > MAX_MARK_IDS) {
            throw ApiException.badRequest("Höchstens " + MAX_MARK_IDS + " IDs pro Aufruf.");
        }
        Instant now = clock.instant();
        int changed = 0;
        for (Article article : articles.findAllWithFeed(new HashSet<>(ids))) {
            if (article.isRead() != read) {
                article.markRead(read, now);
                changed++;
            }
        }
        return changed;
    }

    /**
     * „Alle als gelesen markieren“ für eine Ansicht (FA-4.7). Nur Artikel, die bis {@code before}
     * abgerufen wurden, damit später eingetroffene ungelesen bleiben.
     */
    @Transactional
    public int markAllRead(Long feedId, Long feedFolderId, Instant before) {
        if (before == null) {
            throw ApiException.badRequest("before fehlt.");
        }
        List<Long> ids = articles.findUnreadIds(feedId, feedFolderId, before);
        Instant now = clock.instant();
        int changed = 0;
        for (int i = 0; i < ids.size(); i += MAX_MARK_IDS) {
            changed += articles.markReadByIds(ids.subList(i, Math.min(ids.size(), i + MAX_MARK_IDS)), now);
        }
        indexSync.reindexAfterCommit(ids);
        return changed;
    }

    @Transactional
    public Article star(Long id, boolean starred) {
        Article article = find(id);
        article.star(starred, clock.instant());
        if (starred) {
            signals.record(id, ReadingSignalType.STAR); // FA-K.9
        }
        return article;
    }

    /** Setzt die komplette Liste der Speicherordner eines Artikels (FA-6.2). */
    @Transactional
    public List<Long> setSaveFolders(Long articleId, Collection<Long> folderIds) {
        Article article = find(articleId);
        Set<Long> wanted = new LinkedHashSet<>(folderIds);
        List<SaveFolder> folders = saveFolders.findAllById(wanted);
        if (folders.size() != wanted.size()) {
            throw ApiException.notFound("Mindestens ein Speicherordner wurde nicht gefunden.");
        }
        Instant now = clock.instant();
        Set<Long> current = new HashSet<>();
        for (SavedArticle saved : savedArticles.findByArticleId(articleId)) {
            if (!wanted.contains(saved.getId().getSaveFolderId())) {
                savedArticles.delete(saved);
            } else {
                current.add(saved.getId().getSaveFolderId());
            }
        }
        boolean added = false;
        for (SaveFolder folder : folders) {
            if (!current.contains(folder.getId())) {
                savedArticles.save(new SavedArticle(folder, article, now));
                added = true;
            }
        }
        if (added) {
            signals.record(articleId, ReadingSignalType.SAVE); // FA-K.9
        }
        savedArticles.flush();
        return saveFolderIdsOf(List.of(articleId)).getOrDefault(articleId, List.of());
    }

    @Transactional
    public void removeFromSaveFolder(Long folderId, Long articleId) {
        SavedArticleId id = new SavedArticleId(folderId, articleId);
        if (!savedArticles.existsById(id)) {
            throw ApiException.notFound("Der Artikel liegt nicht in diesem Speicherordner.");
        }
        savedArticles.deleteById(id);
    }

    private Article find(Long id) {
        return articles.findAllWithFeed(List.of(id)).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("Artikel nicht gefunden."));
    }

    private Map<Long, List<Long>> saveFolderIdsOf(List<Long> articleIds) {
        Map<Long, List<Long>> result = new HashMap<>();
        if (articleIds.isEmpty()) {
            return result;
        }
        for (Object[] row : savedArticles.findFolderIdsByArticleIds(articleIds)) {
            result.computeIfAbsent((Long) row[0], k -> new ArrayList<>()).add((Long) row[1]);
        }
        return result;
    }
}
