package de.example.reader.ai;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Trainiert „Wichtig für dich“ jede Nacht neu (FA-K.9), sofern die Funktion an ist. */
@Component
@ConditionalOnProperty(name = "reader.ai.scheduler-enabled", havingValue = "true", matchIfMissing = true)
public class RankingScheduler {

    private static final Logger log = LoggerFactory.getLogger(RankingScheduler.class);

    private final RankingService ranking;
    private final SignalService signals;

    public RankingScheduler(RankingService ranking, SignalService signals) {
        this.ranking = ranking;
        this.signals = signals;
    }

    @Scheduled(cron = "${reader.ai.ranking-cron:0 30 3 * * *}")
    public void run() {
        if (!signals.collecting()) {
            return;
        }
        RankingService.Status status = ranking.train();
        if (status.reason() != null) {
            log.info("Ranking nicht trainiert: {}", status.reason());
        }
    }
}
