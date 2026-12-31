package de.example.reader.notify;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class NotificationPropertiesTest {

    /** Solche Werte würden Benachrichtigungen verschlucken, ohne dass es jemand merkt. */
    @Test
    void rejectsValuesThatWouldSilentlyDropNotifications() {
        assertThatThrownBy(() -> new NotificationProperties(0, null, null, null, null, null))
                .hasMessageContaining("reader.notifications.hourly-limit");
        assertThatThrownBy(() -> new NotificationProperties(null, -1, null, null, null, null))
                .hasMessageContaining("reader.notifications.max-retries");
        assertThatThrownBy(() -> new NotificationProperties(null, null, Duration.ofSeconds(-1), null, null, null))
                .hasMessageContaining("reader.notifications.retry-delay");
        assertThat(new NotificationProperties(1, 0, Duration.ZERO, null, null, null).maxRetries()).isZero();
    }
}
