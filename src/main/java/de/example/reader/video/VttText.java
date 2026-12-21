package de.example.reader.video;

import org.jsoup.parser.Parser;

import java.util.ArrayList;
import java.util.List;

/** Fließtext aus WebVTT-Untertiteln, ohne Zeitangaben, Tags und die Wiederholungen automatischer Untertitel. */
public final class VttText {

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
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].strip();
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
            if (line.startsWith("NOTE") || line.equals("STYLE") || line.equals("REGION")) {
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
        return String.join(" ", kept).replaceAll("\\s+", " ").strip();
    }
}
