package de.example.reader.notify;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.time.ZoneId;

/**
 * Technische Einstellungen für Benachrichtigungen (Abschnitt 10.3).
 *
 * @param hourlyLimit      höchstens so viele Nachrichten je Regel und Stunde (FA-E.3.4)
 * @param maxRetries       Wiederholungen nach einem Fehlschlag (FA-E.3.4)
 * @param retryDelay       Wartezeit vor der ersten Wiederholung, verdoppelt sich je Versuch
 * @param timeout          Zeitlimit je Anfrage an den ntfy-Server
 * @param schedulerEnabled Sammelnachrichten regelmäßig senden
 * @param zone             Zeitzone für Ruhezeiten, Standard: Zeitzone des Systems
 */
@ConfigurationProperties("reader.notifications")
public record NotificationProperties(
        Integer hourlyLimit,
        Integer maxRetries,
        Duration retryDelay,
        Duration timeout,
        Boolean schedulerEnabled,
        ZoneId zone) {

    public NotificationProperties {
        hourlyLimit = hourlyLimit == null ? 10 : hourlyLimit;
        maxRetries = maxRetries == null ? 3 : maxRetries;
        retryDelay = retryDelay == null ? Duration.ofSeconds(2) : retryDelay;
        timeout = timeout == null ? Duration.ofSeconds(10) : timeout;
        schedulerEnabled = schedulerEnabled == null ? Boolean.TRUE : schedulerEnabled;
        zone = zone == null ? ZoneId.systemDefault() : zone;
    }
}
