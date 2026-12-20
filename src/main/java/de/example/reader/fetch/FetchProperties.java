package de.example.reader.fetch;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

import java.time.Duration;

/**
 * Grenzen für den Abruf von Feeds (FA-2.3).
 *
 * @param timeout       Timeout für Verbindung, Antwort und Lesen des Inhalts
 * @param maxSize       maximale Antwortgröße
 * @param maxRedirects  maximale Anzahl Weiterleitungen
 * @param userAgent     User-Agent der Anfragen
 * @param parallelism   höchstens so viele Abrufe laufen parallel
 * @param schedulerEnabled ob der zeitgesteuerte Abruf läuft (in Tests aus)
 */
@ConfigurationProperties("reader.fetch")
public record FetchProperties(
        Duration timeout,
        DataSize maxSize,
        Integer maxRedirects,
        String userAgent,
        Integer parallelism,
        Boolean schedulerEnabled) {

    public FetchProperties {
        timeout = timeout == null ? Duration.ofSeconds(15) : timeout;
        maxSize = maxSize == null ? DataSize.ofMegabytes(5) : maxSize;
        maxRedirects = maxRedirects == null ? 5 : maxRedirects;
        userAgent = userAgent == null ? "RssReader/1.0" : userAgent;
        parallelism = parallelism == null ? 4 : parallelism;
        schedulerEnabled = schedulerEnabled == null ? Boolean.TRUE : schedulerEnabled;
    }
}
