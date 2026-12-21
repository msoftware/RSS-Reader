package de.example.reader.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

class ArticleListRepositoryImpl implements ArticleListRepository {

    @PersistenceContext
    private EntityManager em;

    @Override
    public List<ArticleRow> findRows(ArticleFilter filter) {
        String sortExpr = filter.saveFolderId() != null ? "s.savedAt"
                : filter.starred() ? "a.starredAt"
                : filter.pages() ? "a.fetchedAt" : "a.publishedAt";
        String rankExpr = "coalesce(a.rankScore, -1.0)";
        StringBuilder jpql = new StringBuilder("""
                select new de.example.reader.repository.ArticleRow(a.id, f.id,
                coalesce(f.customTitle, f.title, a.feedTitleSnapshot, f.feedUrl),
                a.title, a.link, a.author, a.summary, a.imageUrl, a.publishedAt, a.read, a.starred, a.hidden,
                a.readingTimeMinutes, a.videoDurationSeconds, a.origin, a.fetchFailed, """)
                .append(sortExpr)
                .append(", a.rankScore) from Article a left join a.feed f");
        Map<String, Object> params = new HashMap<>();
        if (filter.saveFolderId() != null) {
            jpql.append(" join SavedArticle s on s.article = a and s.saveFolder.id = :saveFolderId");
            params.put("saveFolderId", filter.saveFolderId());
        }
        jpql.append(" where 1 = 1");
        if (filter.feedId() != null) {
            jpql.append(" and f.id = :feedId");
            params.put("feedId", filter.feedId());
        }
        if (filter.feedFolderId() != null) {
            jpql.append(" and f.folder.id = :feedFolderId");
            params.put("feedFolderId", filter.feedFolderId());
        }
        if (filter.starred()) {
            jpql.append(" and a.starred = true");
        }
        if (filter.pages()) {
            jpql.append(" and a.origin = de.example.reader.domain.ArticleOrigin.PAGE");
        }
        if (!filter.isCollectionView()) {
            // „Alle Artikel“, Feed-Ordner und Abos zeigen nur Artikel abonnierter Feeds
            jpql.append(" and a.feed is not null");
            if (!filter.includeHidden()) {
                jpql.append(" and a.hidden = false");
            }
            if (filter.unreadOnly()) {
                jpql.append(" and a.read = false");
            }
            if (filter.collapseClusters()) {
                // Dubletten nur zeigen, wenn ihr Leitartikel nicht in derselben Ansicht steht (FA-K.4); ist er
                // schon gelesen, erscheint eine noch ungelesene Dublette im Filter „Ungelesen“ wieder
                jpql.append(" and not exists (select 1 from ArticleCluster c, Article l where c.id = a.clusterId")
                        .append(" and l.id = c.leadArticleId and l.id <> a.id and l.feed is not null");
                if (filter.unreadOnly()) {
                    jpql.append(" and l.read = false");
                }
                if (!filter.includeHidden()) {
                    jpql.append(" and l.hidden = false");
                }
                if (filter.feedId() != null) {
                    jpql.append(" and l.feed.id = :feedId");
                }
                if (filter.feedFolderId() != null) {
                    jpql.append(" and l.feed.folder.id = :feedFolderId");
                }
                jpql.append(")");
            }
        }
        String cmp = filter.oldestFirst() ? ">" : "<";
        if (filter.relevance()) {
            // FA-K.9: höchster Score zuerst, ohne Score (noch kein Embedding) zuletzt
            if (filter.cursorScore() != null && filter.cursorId() != null) {
                jpql.append(" and (").append(rankExpr).append(" < :cursorScore or (").append(rankExpr)
                        .append(" = :cursorScore and a.id < :cursorId))");
                params.put("cursorScore", filter.cursorScore());
                params.put("cursorId", filter.cursorId());
            }
            jpql.append(" order by ").append(rankExpr).append(" desc, a.id desc");
        } else if (filter.cursorKey() != null && filter.cursorId() != null) {
            jpql.append(" and (").append(sortExpr).append(' ').append(cmp).append(" :cursorKey or (")
                    .append(sortExpr).append(" = :cursorKey and a.id ").append(cmp).append(" :cursorId))");
            params.put("cursorKey", filter.cursorKey());
            params.put("cursorId", filter.cursorId());
        }
        if (!filter.relevance()) {
            String dir = filter.oldestFirst() ? "asc" : "desc";
            jpql.append(" order by ").append(sortExpr).append(' ').append(dir).append(", a.id ").append(dir);
        }

        TypedQuery<ArticleRow> query = em.createQuery(jpql.toString(), ArticleRow.class);
        params.forEach(query::setParameter);
        query.setMaxResults(filter.limit());
        return query.getResultList();
    }

    @Override
    public List<Long> findUnreadIds(Long feedId, Long feedFolderId, Instant before) {
        StringBuilder jpql = new StringBuilder(
                "select a.id from Article a where a.read = false and a.feed is not null and a.fetchedAt <= :before");
        if (feedId != null) {
            jpql.append(" and a.feed.id = :feedId");
        }
        if (feedFolderId != null) {
            jpql.append(" and a.feed.folder.id = :feedFolderId");
        }
        TypedQuery<Long> query = em.createQuery(jpql.toString(), Long.class).setParameter("before", before);
        if (feedId != null) {
            query.setParameter("feedId", feedId);
        }
        if (feedFolderId != null) {
            query.setParameter("feedFolderId", feedFolderId);
        }
        return query.getResultList();
    }
}
