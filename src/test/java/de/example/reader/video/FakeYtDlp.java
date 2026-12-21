package de.example.reader.video;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

/** Ersatz für yt-dlp in Tests: verhält sich je nach Video-ID anders. */
public final class FakeYtDlp {

    private FakeYtDlp() {
    }

    public static void main(String[] args) throws Exception {
        List<String> list = Arrays.asList(args);
        if (list.contains("--version")) {
            System.out.println("2026.12.01");
            return;
        }
        String template = list.get(list.indexOf("-o") + 1);
        String url = list.getLast();
        String id = url.substring(url.indexOf("v=") + 2);
        String base = template.replace("%(id)s", id).replace(".%(ext)s", "");
        boolean original = list.get(list.indexOf("--sub-langs") + 1).equals(".*-orig");
        switch (id) {
            case "withsubs000" -> {
                if (original) {
                    write(base + ".en-orig.vtt", "Original " + String.join(" ", list.subList(0, list.indexOf("-o"))));
                } else {
                    write(base + ".de.vtt", "Übersetzt");
                }
            }
            case "manualonly0" -> {
                if (!original) {
                    write(base + ".en.vtt", "Manuell");
                    write(base + ".de.vtt", "Deutsch " + list.get(list.indexOf("--sub-langs") + 1));
                }
            }
            case "partial0000" -> {
                // Eine Spur geschrieben, die nächste mit 429 gescheitert
                write(base + ".en-orig.vtt", "Teilweise");
                System.out.println("ERROR: Unable to download video subtitles for 'de': HTTP Error 429");
                System.exit(1);
            }
            case "nosubs00000" -> {
                // keine Untertitel, Exit-Code 0
            }
            case "sleeping000" -> Thread.sleep(20_000);
            default -> {
                System.out.println("[youtube] " + id + ": Downloading webpage");
                System.out.println("ERROR: [youtube] " + id + ": Video unavailable");
                System.exit(1);
            }
        }
    }

    private static void write(String file, String text) throws Exception {
        Files.writeString(Path.of(file), "WEBVTT\n\n00:00:00.000 --> 00:00:01.000\n" + text + "\n",
                StandardCharsets.UTF_8);
    }

    /** Aufruf dieser Klasse als eigener Prozess. */
    static List<String> command() throws Exception {
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        String classes = Path.of(FakeYtDlp.class.getProtectionDomain().getCodeSource().getLocation().toURI())
                .toString();
        return List.of(java, "-cp", classes, FakeYtDlp.class.getName());
    }
}
