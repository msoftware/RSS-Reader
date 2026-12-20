package de.example.reader.fetch;

import de.example.reader.service.FeedRefreshService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Startet jede Minute die fälligen Abrufe (FA-2.1). Das Intervall je Abo steht in den Einstellungen. */
@Component
@ConditionalOnProperty(name = "reader.fetch.scheduler-enabled", havingValue = "true", matchIfMissing = true)
public class FeedScheduler {

    private final FeedRefreshService refreshService;

    public FeedScheduler(FeedRefreshService refreshService) {
        this.refreshService = refreshService;
    }

    @Scheduled(initialDelayString = "${reader.fetch.initial-delay:15s}", fixedDelayString = "${reader.fetch.check-interval:60s}")
    public void refreshDueFeeds() {
        refreshService.refreshDueFeeds();
    }
}
