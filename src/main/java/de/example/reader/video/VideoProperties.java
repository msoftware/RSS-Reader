package de.example.reader.video;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;

/**
 * Transkripte und Zusammenfassungen von YouTube-Videos.
 *
 * @param ytDlpCommand Aufruf von yt-dlp, als Liste (Programm und feste Argumente), z. B. {@code [yt-dlp]}
 * @param subLangs     Untertitel-Sprachen für {@code --sub-langs}, wenn es keine automatische Spur in der
 *                     gesprochenen Sprache ({@code *-orig}) gibt, z. B. nur von Hand erstellte Untertitel
 * @param timeout      Höchstdauer eines yt-dlp-Aufrufs
 * @param maxAge       nur Videos, die höchstens so alt sind, werden im Hintergrund bearbeitet
 * @param batchSize    so viele Videos je Lauf
 */
@ConfigurationProperties("reader.video")
public record VideoProperties(
        List<String> ytDlpCommand,
        String subLangs,
        Duration timeout,
        Duration maxAge,
        Integer batchSize) {

    public VideoProperties {
        ytDlpCommand = ytDlpCommand == null || ytDlpCommand.isEmpty() ? List.of("yt-dlp") : List.copyOf(ytDlpCommand);
        subLangs = subLangs == null || subLangs.isBlank() ? "de,en" : subLangs;
        timeout = timeout == null ? Duration.ofMinutes(2) : timeout;
        maxAge = maxAge == null ? Duration.ofDays(3) : maxAge;
        batchSize = batchSize == null ? 3 : batchSize;
    }
}
