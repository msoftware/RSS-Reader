package de.example.reader.video;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Holt Untertitel mit yt-dlp (https://github.com/yt-dlp/yt-dlp), das separat installiert sein muss. Es lädt nur die
 * Untertitel, nicht das Video. Zuerst wird nur die Spur in der gesprochenen Sprache ({@code *-orig}) angefordert,
 * nur ohne sie die Sprachen aus {@code reader.video.sub-langs}, in dieser Reihenfolge bevorzugt.
 */
@Component
public class YtDlpTranscriptSource implements TranscriptSource {

    private static final Logger log = LoggerFactory.getLogger(YtDlpTranscriptSource.class);
    private static final Pattern VIDEO_ID = Pattern.compile("[A-Za-z0-9_-]{11}");
    private static final Duration CHECK_TTL = Duration.ofMinutes(10);
    private static final int MAX_OUTPUT = 8_000;
    /** Automatische Spur in der gesprochenen Sprache, z. B. {@code en-orig}. */
    static final String ORIGINAL = ".*-orig";

    private record Check(String reason, Instant at) {
    }

    private final VideoProperties properties;
    private final Clock clock;
    private volatile Check check;

    public YtDlpTranscriptSource(VideoProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    public Optional<Transcript> fetch(String videoId) throws TranscriptException {
        if (videoId == null || !VIDEO_ID.matcher(videoId).matches()) {
            throw new TranscriptException("Ungültige Video-ID.");
        }
        // Erst nur die Spur in der gesprochenen Sprache: Jede weitere Sprache ist ein eigener Abruf, und bei
        // mehreren Abrufen hintereinander antwortet YouTube oft mit 429 (Too Many Requests)
        Optional<Transcript> original = attempt(videoId, ORIGINAL);
        return original.isPresent() ? original : attempt(videoId, properties.subLangs());
    }

    /** Ein Aufruf von yt-dlp für die angegebenen Sprachen. */
    private Optional<Transcript> attempt(String videoId, String subLangs) throws TranscriptException {
        Path dir = null;
        try {
            dir = Files.createTempDirectory("rss-reader-subs");
            List<String> command = new ArrayList<>(properties.ytDlpCommand());
            command.addAll(List.of("--skip-download", "--write-subs", "--write-auto-subs",
                    "--sub-langs", subLangs, "--sub-format", "vtt",
                    "--no-playlist", "--no-progress", "--no-warnings", "--ignore-config",
                    "-o", dir.resolve("%(id)s.%(ext)s").toString(),
                    "--", "https://www.youtube.com/watch?v=" + videoId));
            Run run = run(command, properties.timeout());
            List<Path> files;
            try (Stream<Path> listed = Files.list(dir)) {
                files = listed.filter(p -> p.getFileName().toString().endsWith(".vtt")).toList();
            }
            if (run.exitCode() != 0) {
                if (files.isEmpty()) {
                    throw new TranscriptException("yt-dlp ist fehlgeschlagen: " + lastError(run.output()));
                }
                // Einzelne Sprachen können scheitern, die übrigen sind brauchbar
                log.debug("yt-dlp für Video {} mit Fehler beendet: {}", videoId, lastError(run.output()));
            }
            for (Path file : files.stream().sorted(Comparator.comparingInt(this::rank)).toList()) {
                String text = VttText.toPlain(Files.readString(file, StandardCharsets.UTF_8));
                if (!text.isBlank()) {
                    return Optional.of(new Transcript(language(file), text));
                }
            }
            return Optional.empty();
        } catch (IOException e) {
            throw new TranscriptException(notFound(e) ? notInstalled() : "yt-dlp konnte nicht ausgeführt werden: "
                    + e.getMessage());
        } finally {
            delete(dir);
        }
    }

    @Override
    public String unavailableReason() {
        Check c = check;
        Instant now = clock.instant();
        if (c != null && c.at().plus(CHECK_TTL).isAfter(now)) {
            return c.reason();
        }
        String reason;
        try {
            List<String> command = new ArrayList<>(properties.ytDlpCommand());
            command.add("--version");
            Run run = run(command, Duration.ofSeconds(20));
            reason = run.exitCode() == 0 ? null : "yt-dlp meldet einen Fehler: " + lastError(run.output());
        } catch (IOException | TranscriptException e) {
            reason = e instanceof IOException io && notFound(io) ? notInstalled()
                    : "yt-dlp konnte nicht ausgeführt werden: " + e.getMessage();
        }
        check = new Check(reason, now);
        return reason;
    }

    private String notInstalled() {
        return "yt-dlp wurde nicht gefunden (" + properties.ytDlpCommand().getFirst()
                + "). Bitte installieren oder reader.video.yt-dlp-command setzen.";
    }

    /** Sprachcode aus {@code <id>.<sprache>.vtt}. */
    static String language(Path file) {
        String name = file.getFileName().toString();
        String withoutExt = name.substring(0, name.length() - ".vtt".length());
        int dot = withoutExt.lastIndexOf('.');
        return dot < 0 ? null : withoutExt.substring(dot + 1);
    }

    /** Kleiner ist besser: zuerst {@code *-orig}, dann die Reihenfolge in {@code sub-langs}. */
    int rank(Path file) {
        String lang = language(file);
        if (lang == null) {
            return Integer.MAX_VALUE;
        }
        String lower = lang.toLowerCase(Locale.ROOT);
        if (lower.endsWith("-orig")) {
            return 0;
        }
        String[] wanted = properties.subLangs().split(",");
        for (int i = 0; i < wanted.length; i++) {
            String w = wanted[i].strip().toLowerCase(Locale.ROOT);
            if (!w.isEmpty() && (lower.equals(w) || matches(lower, w))) {
                return i + 1;
            }
        }
        return wanted.length + 1;
    }

    private static boolean matches(String value, String regex) {
        try {
            return value.matches(regex);
        } catch (RuntimeException e) {
            return false;
        }
    }

    private record Run(int exitCode, String output) {
    }

    private static Run run(List<String> command, Duration timeout) throws IOException, TranscriptException {
        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        process.getOutputStream().close();
        StringBuilder output = new StringBuilder();
        Thread reader = Thread.ofVirtual().start(() -> {
            try (InputStream in = process.getInputStream()) {
                byte[] buffer = new byte[4096];
                int n;
                while ((n = in.read(buffer)) >= 0) {
                    synchronized (output) {
                        if (output.length() < MAX_OUTPUT) {
                            output.append(new String(buffer, 0, n, StandardCharsets.UTF_8));
                        }
                    }
                }
            } catch (IOException ignored) {
                // Prozess beendet
            }
        });
        try {
            if (!process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                process.descendants().forEach(ProcessHandle::destroyForcibly);
                process.destroyForcibly();
                throw new TranscriptException("yt-dlp hat nicht innerhalb von " + timeout.toSeconds()
                        + " Sekunden geantwortet.");
            }
            reader.join(Duration.ofSeconds(2));
        } catch (InterruptedException e) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
            throw new TranscriptException("Abgebrochen.");
        }
        synchronized (output) {
            return new Run(process.exitValue(), output.toString());
        }
    }

    /** Letzte Fehlerzeile der Ausgabe, gekürzt. */
    static String lastError(String output) {
        String line = "";
        for (String l : output.strip().split("\\R")) {
            if (l.strip().startsWith("ERROR")) {
                line = l.strip();
                break;
            }
            if (!l.isBlank()) {
                line = l.strip();
            }
        }
        line = line.replaceFirst("^ERROR:\\s*", "");
        return line.isEmpty() ? "ohne Meldung" : line.length() > 300 ? line.substring(0, 300) + "…" : line;
    }

    private static boolean notFound(IOException e) {
        String m = e.getMessage() == null ? "" : e.getMessage();
        return m.contains("error=2") || m.contains("No such file") || m.contains("cannot find")
                || m.contains("Das System kann die angegebene Datei nicht finden");
    }

    private static void delete(Path dir) {
        if (dir == null) {
            return;
        }
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException e) {
                    log.debug("Temporäre Datei {} nicht gelöscht", p);
                }
            });
        } catch (IOException e) {
            log.debug("Temporäres Verzeichnis {} nicht gelöscht", dir);
        }
    }
}
