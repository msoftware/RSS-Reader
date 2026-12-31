package de.example.reader.support;

import de.example.reader.ai.AiSettings;
import de.example.reader.ai.AiSettingsUpdate;
import de.example.reader.notify.NotificationSettings;
import de.example.reader.notify.NotificationSettingsUpdate;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;

/** Records drucken alle Felder; Zugangsdaten dürfen so nicht ins Log geraten (Spring loggt Request-Bodys bei DEBUG). */
class SecretsInLogsTest {

    @Test
    void toStringHidesSecrets() {
        Object[] values = {
                new AiSettings(true, "https://ai.example.org", "geheim1", "m", null, null, "geheim2", null, 1024, null,
                        null, 10, 10, 200, "Deutsch", 0.9, null, null),
                new AiSettingsUpdate(true, "https://ai.example.org", "geheim1", "m", null, null, "geheim2", null, 1024,
                        null, null, 10, 10, 200, "Deutsch", null, null),
                new NotificationSettings("https://ntfy.example.org", "topic", "geheim1", "ich", "geheim2", 3, null,
                        "original", false, LocalTime.MIN, LocalTime.MAX),
                new NotificationSettingsUpdate("https://ntfy.example.org", "topic", "geheim1", "ich", "geheim2", 3, null,
                        "original", false, null, null)};
        for (Object value : values) {
            assertThat(value.toString()).contains("example.org").doesNotContain("geheim");
        }
    }
}
