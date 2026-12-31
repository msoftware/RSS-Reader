package de.example.reader.video;

import org.jsoup.parser.Parser;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Fließtext aus WebVTT-Untertiteln, ohne Zeitangaben, Tags, Geräuschmarken wie {@code [Musik]} und die
 * Wiederholungen automatischer Untertitel.
 */
public final class VttText {

    /** Geräuschmarken automatischer Untertitel, z. B. {@code [music]}, {@code [Applaus]}. */
    private static final Pattern SOUND = Pattern.compile(
            "\\[(?i:music|musik|applause|applaus|laughter|lachen|gelächter|cheering|jubel|noise|geräusch)\\]");

    private VttText() {
    }

    public static String toPlain(String vtt) {
        if (vtt == null || vtt.isBlank()) {
            return "";
        }
        String[] lines = vtt.replace("\r\n", "\n").replace('\r', '\n').split("\n");
        List<String> kept = new ArrayList<>();
        boolean header = true;
        boolean skipBlock = false;
        boolean blockStart = true;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].strip();
            // Nur eine wirklich leere Zeile trennt Blöcke; automatische Untertitel enthalten Zeilen aus Leerzeichen
            boolean firstOfBlock = blockStart;
            blockStart = lines[i].isEmpty();
            if (header) {
                // Kopf bis zur ersten Leerzeile: WEBVTT, Kind, Language
                header = !line.isEmpty();
                continue;
            }
            if (line.isEmpty()) {
                skipBlock = false;
                continue;
            }
            if (skipBlock) {
                continue;
            }
            if (firstOfBlock && (line.equals("NOTE") || line.startsWith("NOTE ") || line.startsWith("NOTE\t")
                    || line.equals("STYLE") || line.equals("REGION"))) {
                skipBlock = true;
                continue;
            }
            boolean cueId = i + 1 < lines.length && lines[i + 1].contains("-->");
            if (line.contains("-->") || cueId) {
                continue;
            }
            String text = Parser.unescapeEntities(line.replaceAll("<[^>]*>", ""), false)
                    .replace('\u00a0', ' ').replaceAll("\\s+", " ").strip();
            if (text.isEmpty() || (!kept.isEmpty() && kept.getLast().equals(text))) {
                continue;
            }
            kept.add(text);
        }
        String text = SOUND.matcher(String.join(" ", kept)).replaceAll("");
        return text.replaceAll("\\s+", " ").replaceAll(" ([,.!?;:])(?=\\s|$)", "$1").strip();
    }
}
