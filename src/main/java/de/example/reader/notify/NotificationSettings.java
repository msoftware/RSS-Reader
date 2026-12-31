package de.example.reader.notify;

import java.time.LocalTime;

/**
 * ntfy-Einstellungen (FA-E.3.1). Token und Passwort sind hier entschlüsselt und verlassen den Server nie.
 *
 * @param serverUrl         ntfy-Server ohne abschließenden Schrägstrich
 * @param topic             Topic; {@code null} = Benachrichtigungen aus
 * @param token             Zugangstoken (Bearer) oder {@code null}
 * @param username          Benutzername für Basic Auth oder {@code null}
 * @param password          Passwort für Basic Auth oder {@code null}
 * @param defaultPriority   Priorität, wenn die Regel keine eigene hat (1 bis 5)
 * @param appUrl            Adresse der eigenen App für Klick-Links oder {@code null}
 * @param clickTarget       {@code original} oder {@code app}
 * @param quietHoursEnabled Ruhezeit aktiv (FA-E.3.6)
 * @param quietStart        Beginn der Ruhezeit (Ortszeit)
 * @param quietEnd          Ende der Ruhezeit (Ortszeit)
 */
public record NotificationSettings(
        String serverUrl,
        String topic,
        String token,
        String username,
        String password,
        int defaultPriority,
        String appUrl,
        String clickTarget,
        boolean quietHoursEnabled,
        LocalTime quietStart,
        LocalTime quietEnd) {

    public static final String DEFAULT_SERVER = "https://ntfy.sh";

    @Override
    public String toString() {
        // Token und Passwort erscheinen nie in Logs
        return "NotificationSettings[" + serverUrl + "]";
    }

    public boolean configured() {
        return topic != null;
    }

    public boolean inQuietHours(LocalTime time) {
        if (!quietHoursEnabled || quietStart.equals(quietEnd)) {
            return false;
        }
        if (quietStart.isBefore(quietEnd)) {
            return !time.isBefore(quietStart) && time.isBefore(quietEnd);
        }
        // über Mitternacht, z. B. 22:00 bis 07:00
        return !time.isBefore(quietStart) || time.isBefore(quietEnd);
    }

    /** Link für einen Artikel: Original oder, bei gesetzter App-Adresse, wahlweise die App. */
    public String clickFor(Long articleId, String originalLink) {
        if (appUrl != null && ("app".equals(clickTarget) || originalLink == null)) {
            return appUrl + "/article/" + articleId;
        }
        return originalLink;
    }
}
