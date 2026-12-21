package de.example.reader.search;

import de.example.reader.ai.AiException;
import de.example.reader.ai.SemanticSearch;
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
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Volltextsuche über alle gespeicherten Artikel (FA-7.1 bis FA-7.5): mehrere Wörter (alle müssen
 * vorkommen), Phrasen in Anführungszeichen, Präfixe mit {@code *}. Ungültige Eingaben werden als
 * einfache Wörter gesucht. Mit {@code mode=hybrid} kommen die nächsten Vektor-Treffer dazu, kombiniert
 * über Reciprocal Rank Fusion (FA-K.5).
 */
@Service
public class SearchService {

    public static final int DEFAULT_SIZE = 50;
    public static final int MAX_SIZE = 200;
    private static final int HIGHLIGHT_LENGTH = 1000;
    /** Volltext-Kandidaten für die Fusion. */
    static final int HYBRID_TEXT_CANDIDATES = 200;
    /** Vektor-Treffer für die Fusion (FA-K.5: die 50 nächsten). */
    static final int HYBRID_VECTOR_CANDIDATES = 50;
    /** Konstante k der Reciprocal Rank Fusion. */
    static final int RRF_K = 60;

    @PersistenceContext
    private EntityManager em;

    private final FeedRepository feeds;
    private final SavedArticleRepository savedArticles;
    private final SemanticSearch semantic;

    public SearchService(FeedRepository feeds, SavedArticleRepository savedArticles, SemanticSearch semantic) {
        this.feeds = feeds;
        this.savedArticles = savedArticles;
        this.semantic = semantic;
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
        String mode = query.mode() == null ? SearchQuery.FULLTEXT : query.mode();
        if (!mode.equals(SearchQuery.FULLTEXT) && !mode.equals(SearchQuery.HYBRID)) {
            throw ApiException.badRequest("mode muss fulltext oder hybrid sein.");
        }

        List<Long> feedIds = null;
        if (query.feedFolderId() != null) {
            feedIds = feeds.findIdsByFolderId(query.feedFolderId());
            if (feedIds.isEmpty()) {
                return new SearchResultPage(List.of(), 0, page, size, Map.of());
            }
        }

        if (mode.equals(SearchQuery.HYBRID) && semantic.unavailableReason() == null) {
            try {
                return hybrid(text, query, feedIds, sort, page, size);
            } catch (AiException e) {
                // Anbieter gerade nicht erreichbar: es bleibt die Volltextsuche
            }
        }

        SearchResult<List<?>> result;
        try {
            result = run(text, false, query, feedIds, sort, page, size);
        } catch (SearchException e) {
            result = run(text, true, query, feedIds, sort, page, size);
        }

        List<SearchHit> hits = result.hits().stream().map(SearchService::toHit).toList();
        return new SearchResultPage(hits, result.total().hitCount(), page, size, saveFolderIdsOf(hits));
    }

    /**
     * Volltext- und Vektor-Treffer, kombiniert über Reciprocal Rank Fusion: Jede Liste trägt
     * {@code 1 / (60 + Rang)} bei. Filter auf Lesestatus und Stern gelten für die Vektor-Treffer über die
     * Datenbank, weil der Vektorindex nur die festen Felder kennt.
     */
    private SearchResultPage hybrid(String text, SearchQuery query, List<Long> feedIds, String sort, int page, int size) {
        Collection<Long> scope = query.feedId() != null ? List.of(query.feedId()) : feedIds;
        List<Long> vectorIds = filterExisting(semantic.nearest(text, scope, HYBRID_VECTOR_CANDIDATES * 2), query)
                .stream().limit(HYBRID_VECTOR_CANDIDATES).toList();
        List<Long> textIds;
        try {
            textIds = textIds(text, false, query, feedIds);
        } catch (SearchException e) {
            textIds = textIds(text, true, query, feedIds);
        }
        Map<Long, Double> scores = new LinkedHashMap<>();
        for (int i = 0; i < textIds.size(); i++) {
            scores.merge(textIds.get(i), 1.0 / (RRF_K + i + 1), Double::sum);
        }
        for (int i = 0; i < vectorIds.size(); i++) {
            scores.merge(vectorIds.get(i), 1.0 / (RRF_K + i + 1), Double::sum);
        }
        Map<Long, java.time.Instant> published = publishedAt(scores.keySet());
        Comparator<Long> newest = Comparator.comparing((Long id) -> published.getOrDefault(id, java.time.Instant.EPOCH))
                .reversed().thenComparing(Comparator.<Long>reverseOrder());
        Comparator<Long> order = sort.equals("newest") ? newest
                : Comparator.comparing((Long id) -> scores.get(id)).reversed().thenComparing(newest);
        List<Long> ranked = scores.keySet().stream().filter(published::containsKey).sorted(order).toList();
        int from = Math.min(page * size, ranked.size());
        List<Long> pageIds = ranked.subList(from, Math.min(from + size, ranked.size()));
        List<SearchHit> hits;
        try {
            hits = hitsFor(pageIds, text, false);
        } catch (SearchException e) {
            hits = hitsFor(pageIds, text, true);
        }
        return new SearchResultPage(hits, ranked.size(), page, size, saveFolderIdsOf(hits), SearchQuery.HYBRID);
    }

    /**
     * Artikel-IDs zu den Wörtern einer Frage, beste zuerst, nur unter {@code restrictTo} (FA-K.10). Jedes Wort
     * zählt einzeln (ODER), weil eine Frage viele Füllwörter enthält.
     */
    @Transactional(readOnly = true)
    public List<Long> anyWordIds(String text, Collection<Long> restrictTo, int limit) {
        String input = text.replaceAll("[\"*+|\\-()~\\\\?!.,:;]", " ").strip();
        if (input.isEmpty() || restrictTo.isEmpty()) {
            return List.of();
        }
        return Search.session(em).search(Article.class)
                .select(f -> f.id(Long.class))
                .where(f -> f.bool()
                        .must(f.simpleQueryString()
                                .field("title").boost(3.0f)
                                .field("summary").boost(1.5f)
                                .fields("content", "author", "feedTitleSnapshot")
                                .matching(input)
                                .defaultOperator(BooleanOperator.OR)
                                .flags(EnumSet.of(SimpleQueryFlag.WHITESPACE)))
                        .filter(f.id().matchingAny(restrictTo)))
                .fetchHits(limit);
    }

    private List<Long> textIds(String text, boolean plainWords, SearchQuery query, List<Long> feedIds) {
        return Search.session(em).search(Article.class)
                .select(f -> f.id(Long.class))
                .where((f, root) -> {
                    root.add(textPredicate(f, text, plainWords));
                    addFilters(f, root, query, feedIds);
                })
                .fetchHits(HYBRID_TEXT_CANDIDATES);
    }

    /** Vektor-Treffer, die es noch gibt und die zu Lesestatus- und Stern-Filter passen. */
    private List<Long> filterExisting(List<Long> ids, SearchQuery query) {
        if (ids.isEmpty()) {
            return ids;
        }
        StringBuilder jpql = new StringBuilder("select a.id from Article a where a.id in :ids");
        if (query.unreadOnly()) {
            jpql.append(" and a.read = false");
        }
        if (query.starred()) {
            jpql.append(" and a.starred = true");
        }
        Set<Long> valid = new HashSet<>(em.createQuery(jpql.toString(), Long.class).setParameter("ids", ids).getResultList());
        return ids.stream().filter(valid::contains).toList();
    }

    private Map<Long, java.time.Instant> publishedAt(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return em.createQuery("select a.id, a.publishedAt from Article a where a.id in :ids", Object[].class)
                .setParameter("ids", ids).getResultList().stream()
                .collect(Collectors.toMap(r -> (Long) r[0], r -> (java.time.Instant) r[1]));
    }

    /** Lädt Treffer in der Reihenfolge der IDs, mit Hervorhebungen, wo der Text passt. */
    private List<SearchHit> hitsFor(List<Long> ids, String text, boolean plainWords) {
        if (ids.isEmpty()) {
            return List.of();
        }
        List<List<?>> rows = Search.session(em).search(Article.class)
                .select(f -> f.composite().from(f.entity(), f.highlight("title"), f.highlight("summary")).asList())
                .where(f -> f.bool().must(f.id().matchingAny(ids)).should(textPredicate(f, text, plainWords)))
                .highlighter(f -> f.plain()
                        .tag("<mark>", "</mark>")
                        .encoder(HighlighterEncoder.HTML)
                        .fragmentSize(HIGHLIGHT_LENGTH)
                        .numberOfFragments(1)
                        .noMatchSize(HIGHLIGHT_LENGTH))
                .fetchHits(ids.size());
        Map<Long, SearchHit> byId = rows.stream().map(SearchService::toHit)
                .collect(Collectors.toMap(h -> h.article().id(), Function.identity()));
        return ids.stream().map(byId::get).filter(h -> h != null).toList();
    }

    private static SearchHit toHit(List<?> row) {
        Article a = (Article) row.get(0);
        ArticleRow article = new ArticleRow(a.getId(), a.getFeedId(), a.getFeedTitle(), a.getTitle(), a.getLink(),
                a.getAuthor(), a.getSummary(), a.getImageUrl(), a.getPublishedAt(), a.isRead(), a.isStarred(), a.isHidden(),
                a.getReadingTimeMinutes(), a.getVideoDurationSeconds(), a.getOrigin(), a.isFetchFailed(),
                a.getPublishedAt(), a.getRankScore());
        return new SearchHit(article, first(row.get(1)), first(row.get(2)));
    }

    private Map<Long, List<Long>> saveFolderIdsOf(List<SearchHit> hits) {
        Map<Long, List<Long>> saveFolderIds = new HashMap<>();
        List<Long> ids = hits.stream().map(h -> h.article().id()).toList();
        if (!ids.isEmpty()) {
            for (Object[] r : savedArticles.findFolderIdsByArticleIds(ids)) {
                saveFolderIds.computeIfAbsent((Long) r[0], k -> new ArrayList<>()).add((Long) r[1]);
            }
        }
        return saveFolderIds;
    }

    private SearchResult<List<?>> run(String text, boolean plainWords, SearchQuery query, List<Long> feedIds,
                                      String sort, int page, int size) {
        SearchSession session = Search.session(em);
        return session.search(Article.class)
                .select(f -> f.composite().from(f.entity(), f.highlight("title"), f.highlight("summary")).asList())
                .where((f, root) -> {
                    root.add(textPredicate(f, text, plainWords));
                    addFilters(f, root, query, feedIds);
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

    private static void addFilters(SearchPredicateFactory f,
                                   org.hibernate.search.engine.search.predicate.dsl.SimpleBooleanPredicateClausesCollector<?, ?> root,
                                   SearchQuery query, List<Long> feedIds) {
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
