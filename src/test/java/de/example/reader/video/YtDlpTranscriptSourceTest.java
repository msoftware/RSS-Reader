package de.example.reader.video;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class YtDlpTranscriptSourceTest {

    private static YtDlpTranscriptSource source(List<String> command, Duration timeout) {
        return new YtDlpTranscriptSource(new VideoProperties(command, null, timeout, null, null), Clock.systemUTC());
    }

    @Test
    void prefersTheOriginalLanguageTrackAndPassesSubtitleOptions() throws Exception {
        YtDlpTranscriptSource source = source(FakeYtDlp.command(), Duration.ofSeconds(30));
        TranscriptSource.Transcript t = source.fetch("withsubs000").orElseThrow();
        assertThat(t.language()).isEqualTo("en-orig");
        assertThat(t.text()).startsWith("Original ").contains("--skip-download", "--write-auto-subs",
                "--sub-langs .*-orig", "--sub-format vtt", "--ignore-config");

        // Ohne Originalspur: zweiter Aufruf mit den eingestellten Sprachen, in deren Reihenfolge
        TranscriptSource.Transcript manual = source.fetch("manualonly0").orElseThrow();
        assertThat(manual.language()).isEqualTo("de");
        assertThat(manual.text()).isEqualTo("Deutsch de,en");
        // Scheitert eine weitere Spur (429), zählt die schon geschriebene
        assertThat(source.fetch("partial0000")).get().extracting(TranscriptSource.Transcript::text)
                .isEqualTo("Teilweise");
        assertThat(source.fetch("nosubs00000")).isEmpty();
        assertThat(source.unavailableReason()).isNull();
    }

    @Test
    void reportsErrorsTimeoutsAndMissingProgram() throws Exception {
        YtDlpTranscriptSource source = source(FakeYtDlp.command(), Duration.ofSeconds(30));
        assertThatThrownBy(() -> source.fetch("unavailabl1"))
                .isInstanceOf(TranscriptSource.TranscriptException.class)
                .hasMessage("yt-dlp ist fehlgeschlagen: [youtube] unavailabl1: Video unavailable");
        assertThatThrownBy(() -> source.fetch("../../etc/x"))
                .hasMessage("Ungültige Video-ID.");

        YtDlpTranscriptSource slow = source(FakeYtDlp.command(), Duration.ofSeconds(1));
        assertThatThrownBy(() -> slow.fetch("sleeping000"))
                .hasMessageContaining("nicht innerhalb von 1 Sekunden");

        YtDlpTranscriptSource missing = source(List.of("gibt-es-nicht-yt-dlp"), Duration.ofSeconds(5));
        assertThat(missing.unavailableReason()).startsWith("yt-dlp wurde nicht gefunden (gibt-es-nicht-yt-dlp)");
        assertThatThrownBy(() -> missing.fetch("withsubs000")).hasMessageStartingWith("yt-dlp wurde nicht gefunden");
    }

    @Test
    void readsLanguageFromFileName() {
        assertThat(YtDlpTranscriptSource.language(Path.of("abc.de-DE.vtt"))).isEqualTo("de-DE");
        assertThat(YtDlpTranscriptSource.lastError("x\nERROR: kaputt\nweiter")).isEqualTo("kaputt");
        assertThat(YtDlpTranscriptSource.lastError("")).isEqualTo("ohne Meldung");
    }
}
