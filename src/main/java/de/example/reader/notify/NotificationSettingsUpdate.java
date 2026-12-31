package de.example.reader.notify;

/**
 * Änderung der ntfy-Einstellungen (PUT). Für {@code token} und {@code password} gilt:
 * {@code null} = unverändert, leer = entfernen.
 */
public record NotificationSettingsUpdate(
        String serverUrl,
        String topic,
        String token,
        String username,
        String password,
        Integer defaultPriority,
        String appUrl,
        String clickTarget,
        Boolean quietHoursEnabled,
        String quietStart,
        String quietEnd) {

    @Override
    public String toString() {
        // Spring loggt Request-Bodys bei DEBUG; Token und Passwort erscheinen nie in Logs
        return "NotificationSettingsUpdate[" + serverUrl + "]";
    }
}
