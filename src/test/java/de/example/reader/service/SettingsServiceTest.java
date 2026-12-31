package de.example.reader.service;

import de.example.reader.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SettingsServiceTest extends IntegrationTest {

    @Autowired
    SettingsService settings;

    @Test
    void returnsDefaults() {
        assertThat(settings.get()).isEqualTo(AppSettings.DEFAULTS);
    }

    @Test
    void storesValues() {
        AppSettings updated = settings.update(Map.of("viewMode", "compact", "autoMarkRead", false,
                "unreadOnly", false, "sortOrder", "oldest", "refreshIntervalMinutes", 60, "retentionDays", 30,
                "darkMode", true));
        assertThat(updated).isEqualTo(new AppSettings("compact", false, false, "oldest", 60, 30, true, false));
        assertThat(settings.update(Map.of("viewMode", "expanded")).viewMode()).isEqualTo("expanded");
    }

    @Test
    void rejectsInvalidValues() {
        assertThatThrownBy(() -> settings.update(Map.of("viewMode", "grid"))).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> settings.update(Map.of("autoMarkRead", "ja"))).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> settings.update(Map.of("refreshIntervalMinutes", 1))).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> settings.update(Map.of("retentionDays", 2.5))).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> settings.update(Map.of("unbekannt", 1))).isInstanceOf(ApiException.class);
    }

    @Test
    void ignoresCorruptStoredValues() {
        jdbc.update("insert into setting (setting_key, setting_value) values ('retentionDays', 'abc')");
        jdbc.update("insert into setting (setting_key, setting_value) values ('viewMode', 'grid')");
        assertThat(settings.get().retentionDays()).isEqualTo(90);
        assertThat(settings.get().viewMode()).isEqualTo("expanded");
    }

    /** 2^32 + 5 wird als int zu 5 und darf nicht durch die Bereichsprüfung rutschen. */
    @Test
    void rejectsNumbersThatOverflowInt() {
        assertThatThrownBy(() -> settings.update(Map.of("refreshIntervalMinutes", 4_294_967_301L)))
                .isInstanceOf(ApiException.class);
        assertThat(settings.update(Map.of("refreshIntervalMinutes", 45L)).refreshIntervalMinutes()).isEqualTo(45);
    }
}
