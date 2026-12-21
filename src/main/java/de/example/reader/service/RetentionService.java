package de.example.reader.service;

import de.example.reader.repository.AiResultRepository;
import de.example.reader.repository.AiUsageRepository;
import de.example.reader.repository.ArticleRepository;
import de.example.reader.repository.NotificationLogRepository;
import de.example.reader.search.IndexSyncService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Löscht täglich gelesene Artikel, die älter als {@code retentionDays} sind (Abschnitt 3).
 * Artikel mit Stern oder in einem Speicherordner und gespeicherte Seiten bleiben immer erhalten.
 */
@Service
public class RetentionService {

    private static final Logger log = LoggerFactory.getLogger(RetentionService.class);

    private final ArticleRepository articles;
    private final NotificationLogRepository notificationLogs;
    private final SettingsService settings;
    private final IndexSyncService indexSync;
    private final FeedStatsService stats;
    private final AiResultRepository aiResults;
    private final AiUsageRepository aiUsage;
    private final Clock clock;
    private final int keepPerFeed;

    public RetentionService(ArticleRepository articles, NotificationLogRepository notificationLogs,
                            SettingsService settings, IndexSyncService indexSync, FeedStatsService stats,
                            AiResultRepository aiResults, AiUsageRepository aiUsage, Clock clock,
                            @Value("${reader.retention.keep-per-feed:200}") int keepPerFeed) {
        this.articles = articles;
        this.notificationLogs = notificationLogs;
        this.settings = settings;
        this.indexSync = indexSync;
        this.stats = stats;
        this.aiResults = aiResults;
        this.aiUsage = aiUsage;
        this.clock = clock;
        this.keepPerFeed = keepPerFeed;
    }

    @Scheduled(cron = "${reader.retention.cron:0 30 3 * * *}")
    @Transactional
    public void scheduledCleanup() {
        int deleted = cleanup();
        log.info("Aufbewahrung: {} alte gelesene Artikel gelöscht", deleted);
    }

    @Transactional
    public int cleanup() {
        return cleanup(keepPerFeed);
    }

    /** Wie {@link #cleanup()}, aber mit eigener Anzahl der je Abo behaltenen Artikel. */
    @Transactional
    public int cleanup(int keep) {
        Instant cutoff = clock.instant().minus(Duration.ofDays(settings.get().retentionDays()));
        // Benachrichtigungs-Log: 30 Tage reichen für Drosselung und Fehlersuche
        notificationLogs.deleteOlderThan(clock.instant().minus(Duration.ofDays(30)));
        stats.cleanup();
        // Digests ohne Artikelbezug: 30 Tage; KI-Verbrauch: gut ein Jahr
        aiResults.deleteUnattachedOlderThan(clock.instant().minus(Duration.ofDays(30)));
        aiUsage.deleteOlderThan(java.time.LocalDate.ofInstant(clock.instant(), java.time.ZoneId.systemDefault()).minusDays(400));
        List<Long> ids = articles.findExpiredIds(cutoff, keep);
        int deleted = 0;
        for (int i = 0; i < ids.size(); i += 1000) {
            deleted += articles.deleteByIds(ids.subList(i, Math.min(ids.size(), i + 1000)));
        }
        indexSync.purge(ids);
        return deleted;
    }
}
