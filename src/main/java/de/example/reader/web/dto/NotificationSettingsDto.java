package de.example.reader.web.dto;

import de.example.reader.notify.NotificationSettings;

/** ntfy-Einstellungen ohne Token und Passwort (FA-E.3.1). */
public record NotificationSettingsDto(
        String serverUrl,
        String topic,
        boolean hasToken,
        String username,
        boolean hasPassword,
        int defaultPriority,
        String appUrl,
        String clickTarget,
        boolean quietHoursEnabled,
        String quietStart,
        String quietEnd) {

    public static NotificationSettingsDto of(NotificationSettings s) {
        return new NotificationSettingsDto(s.serverUrl(), s.topic(), s.token() != null, s.username(),
                s.password() != null, s.defaultPriority(), s.appUrl(), s.clickTarget(), s.quietHoursEnabled(),
                s.quietStart().toString(), s.quietEnd().toString());
    }
}
