package de.example.reader.notify;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Prüft regelmäßig, ob Sammelnachrichten fällig sind (FA-E.3.4, FA-E.3.6). */
@Component
@ConditionalOnProperty(name = "reader.notifications.scheduler-enabled", havingValue = "true", matchIfMissing = true)
public class NotificationScheduler {

    private final NotificationService notifications;

    public NotificationScheduler(NotificationService notifications) {
        this.notifications = notifications;
    }

    @Scheduled(initialDelayString = "${reader.notifications.flush-interval:60s}",
            fixedDelayString = "${reader.notifications.flush-interval:60s}")
    public void flush() {
        notifications.flushAsync();
    }
}
