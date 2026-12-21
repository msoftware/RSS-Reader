package de.example.reader.service;

import de.example.reader.domain.Article;
import de.example.reader.domain.Feed;
import de.example.reader.repository.ArticleRepository;
import de.example.reader.repository.FeedDailyStatRepository;
import de.example.reader.repository.FeedFolderRepository;
import de.example.reader.repository.FeedRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Feed-Statistiken (Abschnitt 10.8): zählt neue und geöffnete Artikel je Abo und Tag mit und
 * liefert die Daten für Tabelle und Diagramm.
 */
@Service
public class FeedStatsService {

    /** Ohne neuen Artikel seit so vielen Tagen gilt ein Abo als inaktiv (FA-E.8.1). */
    public static final int INACTIVE_DAYS = 90;
    /** Zeitraum für „Geöffnet“. */
    public static final int OPENED_DAYS = 30;
    /** Zeitraum für „Artikel pro Woche“: die letzten 4 Wochen. */
    public static final int WEEKLY_DAYS = 28;
    /** So lange bleiben die Tageszähler erhalten. */
    public static final int KEEP_DAYS = 400;
    public static final int MAX_DAILY_DAYS = 365;

    public enum Status { OK, INACTIVE, ERROR }

    /** Eine Zeile der Statistik-Tabelle. */
    public record FeedStat(Long feedId, String title, Long folderId, String folderName, boolean paused,
                           double articlesPerWeek, Instant lastArticleAt, long unread, Integer openedPercent,
                           long starredOrSaved, Status status, Instant errorSince, String lastError) {
    }

    public record DailyCount(LocalDate day, long newArticles) {
    }

    private final FeedDailyStatRepository stats;
    private final ArticleRepository articles;
    private final FeedRepository feeds;
    private final FeedFolderRepository folders;
    private final Clock clock;
    private final ZoneId zone = ZoneId.systemDefault();

    public FeedStatsService(FeedDailyStatRepository stats, ArticleRepository articles, FeedRepository feeds,
                            FeedFolderRepository folders, Clock clock) {
        this.stats = stats;
        this.articles = articles;
        this.feeds = feeds;
        this.folders = folders;
        this.clock = clock;
    }

    /** Tag in der Zeitzone des Servers. */
    public LocalDate day(Instant instant) {
        return instant.atZone(zone).toLocalDate();
    }

    /**
     * Zählt neue Artikel eines Abos, jeweils am Tag ihrer Veröffentlichung (höchstens heute), damit
     * „Artikel pro Woche“ auch direkt nach dem Abonnieren stimmt.
     */
    @Transactional
    public void recordNew(Long feedId, Collection<Instant> publishedAt) {
        if (publishedAt.isEmpty()) {
            return;
        }
        LocalDate today = day(clock.instant());
        Map<LocalDate, Integer> byDay = new HashMap<>();
        for (Instant instant : publishedAt) {
            LocalDate day = day(instant);
            byDay.merge(day.isAfter(today) ? today : day, 1, Integer::sum);
        }
        byDay.forEach((day, count) -> stats.increment(feedId, day, count, 0));
    }

    /**
     * Meldet aufgeklappte oder im Original geöffnete Artikel (FA-E.8.3). Jeder Artikel zählt nur
     * beim ersten Mal. Liefert die Anzahl neu gezählter Artikel.
     */
    @Transactional
    public int recordOpened(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return 0;
        }
        if (ids.size() > ArticleService.MAX_MARK_IDS) {
            throw ApiException.badRequest("Höchstens " + ArticleService.MAX_MARK_IDS + " IDs pro Aufruf.");
        }
        Instant now = clock.instant();
        Map<Long, Integer> byFeed = new HashMap<>();
        List<Article> opened = articles.findNotOpened(new HashSet<>(ids));
        for (Article article : opened) {
            article.setOpenedAt(now);
            if (article.getFeed() != null) {
                byFeed.merge(article.getFeed().getId(), 1, Integer::sum);
            }
        }
        LocalDate today = day(now);
        byFeed.forEach((feedId, count) -> stats.increment(feedId, today, 0, count));
        return opened.size();
    }

    /** Tabelle mit einer Zeile je Abo (FA-E.8.1). */
    @Transactional(readOnly = true)
    public List<FeedStat> feeds() {
        Instant now = clock.instant();
        LocalDate today = day(now);
        Map<Long, long[]> weekly = sums(today.minusDays(WEEKLY_DAYS - 1L));
        Map<Long, long[]> monthly = sums(today.minusDays(OPENED_DAYS - 1L));
        Map<Long, Instant> latest = new HashMap<>();
        for (Object[] row : articles.findLatestPublishedByFeed()) {
            latest.put((Long) row[0], (Instant) row[1]);
        }
        Map<Long, Long> unread = counts(articles.countUnreadByFeed());
        Map<Long, Long> kept = counts(articles.countKeptByFeed());
        Instant inactiveBefore = now.minus(Duration.ofDays(INACTIVE_DAYS));

        List<FeedStat> result = new ArrayList<>();
        for (Feed feed : feeds.findAllOrdered()) {
            Long id = feed.getId();
            long[] week = weekly.getOrDefault(id, new long[2]);
            long[] month = monthly.getOrDefault(id, new long[2]);
            Integer openedPercent = month[0] == 0 ? null
                    : (int) Math.min(100, Math.round(month[1] * 100.0 / month[0]));
            Instant lastArticle = latest.get(id);
            Instant reference = lastArticle != null ? lastArticle : feed.getCreatedAt();
            Status status = feed.getErrorCount() > 0 ? Status.ERROR
                    : reference.isBefore(inactiveBefore) ? Status.INACTIVE : Status.OK;
            Instant errorSince = status != Status.ERROR ? null
                    : feed.getErrorSince() != null ? feed.getErrorSince() : feed.getLastSuccessAt();
            result.add(new FeedStat(id, feed.getDisplayTitle(), feed.getFolderId(),
                    feed.getFolder() == null ? null : feed.getFolder().getName(), feed.isPaused(),
                    Math.round(week[0] / 4.0 * 10) / 10.0, lastArticle, unread.getOrDefault(id, 0L),
                    openedPercent, kept.getOrDefault(id, 0L), status, errorSince,
                    status == Status.ERROR ? feed.getLastError() : null));
        }
        return result;
    }

    /** Neue Artikel je Tag für das Diagramm (FA-E.8.4), lückenlos bis heute. */
    @Transactional(readOnly = true)
    public List<DailyCount> daily(Integer days, Long feedFolderId) {
        int count = days == null ? OPENED_DAYS : days;
        if (count < 1 || count > MAX_DAILY_DAYS) {
            throw ApiException.badRequest("days muss zwischen 1 und " + MAX_DAILY_DAYS + " liegen.");
        }
        if (feedFolderId != null && !folders.existsById(feedFolderId)) {
            throw ApiException.notFound("Feed-Ordner nicht gefunden.");
        }
        LocalDate today = day(clock.instant());
        LocalDate from = today.minusDays(count - 1L);
        List<Object[]> rows = feedFolderId == null ? stats.newPerDay(from) : stats.newPerDayInFolder(from, feedFolderId);
        Map<LocalDate, Long> byDay = new TreeMap<>();
        for (Object[] row : rows) {
            byDay.put((LocalDate) row[0], ((Number) row[1]).longValue());
        }
        List<DailyCount> result = new ArrayList<>(count);
        for (LocalDate day = from; !day.isAfter(today); day = day.plusDays(1)) {
            result.add(new DailyCount(day, byDay.getOrDefault(day, 0L)));
        }
        return result;
    }

    /** Alte Tageszähler aufräumen; läuft mit der Aufbewahrung. */
    @Transactional
    public int cleanup() {
        return stats.deleteOlderThan(day(clock.instant()).minusDays(KEEP_DAYS));
    }

    private Map<Long, long[]> sums(LocalDate from) {
        Map<Long, long[]> result = new HashMap<>();
        for (Object[] row : stats.sumByFeedSince(from)) {
            result.put((Long) row[0], new long[]{((Number) row[1]).longValue(), ((Number) row[2]).longValue()});
        }
        return result;
    }

    private static Map<Long, Long> counts(List<Object[]> rows) {
        Map<Long, Long> result = new HashMap<>();
        for (Object[] row : rows) {
            result.put((Long) row[0], ((Number) row[1]).longValue());
        }
        return result;
    }
}
