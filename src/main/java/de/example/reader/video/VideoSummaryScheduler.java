package de.example.reader.video;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Fasst neue YouTube-Videos regelmäßig zusammen; ist die Funktion aus, tut ein Durchlauf nichts. */
@Component
@ConditionalOnProperty(name = "reader.ai.scheduler-enabled", havingValue = "true", matchIfMissing = true)
public class VideoSummaryScheduler {

    private static final Logger log = LoggerFactory.getLogger(VideoSummaryScheduler.class);

    private final VideoSummaryService videos;

    public VideoSummaryScheduler(VideoSummaryService videos) {
        this.videos = videos;
    }

    @Scheduled(initialDelayString = "${reader.video.initial-delay:60s}", fixedDelayString = "${reader.video.interval:2m}")
    public void run() {
        try {
            videos.process();
        } catch (RuntimeException e) {
            log.warn("Video-Zusammenfassungen fehlgeschlagen: {}", e.getMessage());
        }
    }
}
