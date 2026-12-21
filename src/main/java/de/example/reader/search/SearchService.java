package de.example.reader.search;

import de.example.reader.domain.Article;
import de.example.reader.repository.ArticleRow;
import de.example.reader.repository.FeedRepository;
import de.example.reader.repository.SavedArticleRepository;
import de.example.reader.service.ApiException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.hibernate.search.engine.search.common.BooleanOperator;
import org.hibernate.search.engine.search.highlighter.dsl.HighlighterEncoder;
import org.hibernate.search.engine.search.predicate.dsl.SearchPredicateFactory;
import org.hibernate.search.engine.search.predicate.dsl.SimpleQueryFlag;
import org.hibernate.search.engine.search.predicate.SearchPredicate;
import org.hibernate.search.engine.search.query.SearchResult;
import org.hibernate.search.mapper.orm.Search;
import org.hibernate.search.mapper.orm.session.SearchSession;
import org.hibernate.search.util.common.SearchException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Volltextsuche über alle gespeicherten Artikel (FA-7.1 bis FA-7.5): mehrere Wörter (alle müssen
 * vorkommen), Phrasen in Anführungszeichen, Präfixe mit {@code *}. Ungültige Eingaben werden als
 * einfache Wörter gesucht.
 */
@Service
public class SearchService {

    public static final int DEFAULT_SIZE = 50;
    public static final int MAX_SIZE = 200;
    private static final int HIGHLIGHT_LENGTH = 1000;

    @PersistenceContext
    private EntityManager em;

    private final FeedRepository feeds;
    private final SavedArticleRepository savedArticles;

    public SearchService(FeedRepository feeds, SavedArticleRepository savedArticles) {
        this.feeds = feeds;
        this.savedArticles = savedArticles;
    }

    @Transactional(readOnly = true)
    public SearchResultPage search(SearchQuery query) {
        String text = query.q() == null ? "" : query.q().strip();
        if (text.isEmpty()) {
            throw ApiException.badRequest("Bitte einen Suchbegriff eingeben.");
        }
        if (text.length() > 500) {
            throw ApiException.badRequest("Der Suchbegriff ist zu lang.");
        }
        int page = query.page() == null ? 0 : query.page();
        int size = query.size() == null ? DEFAULT_SIZE : query.size();
        if (page < 0 || size < 1 || size > MAX_SIZE) {
            throw ApiException.badRequest("Ungültige Seite oder Seitengröße.");
        }
        String sort = query.sort() == null ? "relevance" : query.sort();
        if (!sort.equals("relevance") && !sort.equals("newest")) {
            throw ApiException.badRequest("sort muss relevance oder newest sein.");
        }

        List<Long> feedIds = null;
        if (query.feedFolderId() != null) {
            feedIds = feeds.findIdsByFolderId(query.feedFolderId());
            if (feedIds.isEmpty()) {
                return new SearchResultPage(List.of(), 0, page, size, Map.of());
            }
        }

        SearchResult<List<?>> result;
        try {
            result = run(text, false, query, feedIds, sort, page, size);
        } catch (SearchException e) {
            result = run(text, true, query, feedIds, sort, page, size);
        }

        List<SearchHit> hits = new ArrayList<>();
        for (List<?> row : result.hits()) {
            Article a = (Article) row.get(0);
            ArticleRow article = new ArticleRow(a.getId(), a.getFeedId(), a.getFeedTitle(), a.getTitle(), a.getLink(),
                    a.getAuthor(), a.getSummary(), a.getImageUrl(), a.getPublishedAt(), a.isRead(), a.isStarred(), a.isHidden(),
                    a.getReadingTimeMinutes(), a.getVideoDurationSeconds(), a.getOrigin(), a.isFetchFailed(),
                    a.getPublishedAt());
            hits.add(new SearchHit(article, first(row.get(1)), first(row.get(2))));
        }
        Map<Long, List<Long>> saveFolderIds = new HashMap<>();
        List<Long> ids = hits.stream().map(h -> h.article().id()).toList();
        if (!ids.isEmpty()) {
            for (Object[] r : savedArticles.findFolderIdsByArticleIds(ids)) {
                saveFolderIds.computeIfAbsent((Long) r[0], k -> new ArrayList<>()).add((Long) r[1]);
            }
        }
        return new SearchResultPage(hits, result.total().hitCount(), page, size, saveFolderIds);
    }

    private SearchResult<List<?>> run(String text, boolean plainWords, SearchQuery query, List<Long> feedIds,
                                      String sort, int page, int size) {
        SearchSession session = Search.session(em);
        return session.search(Article.class)
                .select(f -> f.composite().from(f.entity(), f.highlight("title"), f.highlight("summary")).asList())
                .where((f, root) -> {
                    root.add(textPredicate(f, text, plainWords));
                    if (query.feedId() != null) {
                        root.add(f.match().field("feedId").matching(query.feedId()));
                    }
                    if (feedIds != null) {
                        root.add(f.terms().field("feedId").matchingAny(feedIds));
                    }
                    if (query.unreadOnly()) {
                        root.add(f.match().field("read").matching(false));
                    }
                    if (query.starred()) {
                        root.add(f.match().field("starred").matching(true));
                    }
                })
                .highlighter(f -> f.plain()
                        .tag("<mark>", "</mark>")
                        .encoder(HighlighterEncoder.HTML)
                        .fragmentSize(HIGHLIGHT_LENGTH)
                        .numberOfFragments(1)
                        .noMatchSize(HIGHLIGHT_LENGTH))
                .sort(f -> sort.equals("newest")
                        ? f.field("publishedAt").desc()
                        : f.composite().add(f.score()).add(f.field("publishedAt").desc()))
                .fetch(page * size, size);
    }

    private static SearchPredicate textPredicate(SearchPredicateFactory f, String text, boolean plainWords) {
        String input = plainWords ? text.replaceAll("[\"*+|\\-()~\\\\]", " ").strip() : text;
        EnumSet<SimpleQueryFlag> flags = plainWords
                ? EnumSet.of(SimpleQueryFlag.WHITESPACE)
                : EnumSet.of(SimpleQueryFlag.WHITESPACE, SimpleQueryFlag.PHRASE, SimpleQueryFlag.PREFIX);
        if (input.isEmpty()) {
            return f.matchNone().toPredicate();
        }
        return f.simpleQueryString()
                .field("title").boost(3.0f)
                .field("summary").boost(1.5f)
                .fields("content", "author", "feedTitleSnapshot")
                .matching(input)
                .defaultOperator(BooleanOperator.AND)
                .flags(flags)
                .toPredicate();
    }

    private static String first(Object highlights) {
        if (highlights instanceof List<?> list && !list.isEmpty()) {
            return (String) list.getFirst();
        }
        return null;
    }
}
