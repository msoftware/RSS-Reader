package de.example.reader.process;

import org.jsoup.Jsoup;

/** Geschätzte Lesezeit (FA-E.7.1): Wörter geteilt durch 200 pro Minute, aufgerundet, mindestens 1. */
public final class ReadingTime {

    public static final int WORDS_PER_MINUTE = 200;

    private ReadingTime() {
    }

    /** Lesezeit für bereinigtes HTML; {@code null}, wenn es keinen Text gibt. */
    public static Integer ofHtml(String html) {
        if (html == null || html.isBlank()) {
            return null;
        }
        return ofText(Jsoup.parseBodyFragment(html).text());
    }

    public static Integer ofText(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        int words = text.strip().split("\\s+").length;
        return Math.max(1, (words + WORDS_PER_MINUTE - 1) / WORDS_PER_MINUTE);
    }
}
