package de.example.reader.ai;

import java.text.Normalizer;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Erkennt die Sprache eines Textes über häufige Wörter (FA-K.12). Kennt zehn europäische Sprachen; bei zu wenig
 * Text oder unklarem Ergebnis {@code null}.
 */
public final class LanguageGuess {

    static final int MIN_WORDS = 15;
    static final int MIN_HITS = 4;
    static final int MAX_CHARS = 3000;

    private static final Pattern WORD = Pattern.compile("\\p{L}+");

    private static final Map<String, Set<String>> STOPWORDS = new LinkedHashMap<>();

    static {
        STOPWORDS.put("de", Set.of("der", "die", "das", "und", "ist", "nicht", "mit", "sich", "auch", "auf", "für",
                "von", "dem", "den", "ein", "eine", "einer", "zu", "im", "ich", "es", "wird", "werden", "wurde", "nach",
                "bei", "aus", "über", "noch", "sind", "wie", "oder", "aber", "nur", "dass"));
        STOPWORDS.put("en", Set.of("the", "and", "is", "are", "was", "were", "of", "to", "that", "it", "for", "with",
                "as", "on", "be", "this", "by", "have", "has", "from", "not", "at", "which", "you", "they", "their",
                "will", "would", "been", "or", "but", "can", "more", "its"));
        STOPWORDS.put("fr", Set.of("le", "la", "les", "et", "est", "des", "une", "un", "du", "dans", "pour", "que", "qui",
                "pas", "sur", "au", "avec", "ce", "sont", "par", "plus", "ont", "été", "mais", "aux", "cette", "il",
                "elle", "nous", "vous"));
        STOPWORDS.put("es", Set.of("el", "los", "las", "y", "es", "que", "en", "una", "por", "con", "para", "del", "se",
                "no", "su", "al", "lo", "como", "más", "pero", "sus", "este", "esta", "también", "fue", "han", "ha"));
        STOPWORDS.put("it", Set.of("il", "di", "che", "è", "e", "una", "per", "non", "della", "con", "sono", "si",
                "nel", "alla", "ma", "anche", "gli", "dei", "delle", "questo", "come", "più", "stato", "essere"));
        STOPWORDS.put("nl", Set.of("de", "het", "een", "en", "van", "is", "dat", "op", "te", "niet", "zijn", "voor",
                "met", "die", "er", "ook", "aan", "maar", "wordt", "door", "naar", "bij", "worden", "heeft", "dit"));
        STOPWORDS.put("pt", Set.of("o", "os", "e", "é", "de", "que", "em", "um", "uma", "para", "com", "não", "do", "da",
                "dos", "das", "no", "na", "por", "mais", "se", "foi", "são", "também", "ao", "pelo", "pela"));
        STOPWORDS.put("pl", Set.of("i", "w", "na", "nie", "się", "z", "że", "do", "jest", "to", "jak", "o", "po", "ale",
                "dla", "od", "są", "przez", "jego", "tak", "oraz", "być", "już", "tylko"));
        STOPWORDS.put("sv", Set.of("och", "att", "det", "som", "en", "är", "på", "för", "med", "av", "till", "den",
                "inte", "har", "om", "ett", "var", "jag", "kan", "ska", "också", "från", "eller"));
        STOPWORDS.put("da", Set.of("og", "at", "det", "er", "en", "til", "på", "for", "med", "af", "som", "den", "ikke",
                "har", "de", "et", "var", "jeg", "fra", "kan", "skal", "også", "eller", "være"));
    }

    private static final Map<String, String> NAMES = Map.of(
            "de", "Deutsch", "en", "Englisch", "fr", "Französisch", "es", "Spanisch", "it", "Italienisch",
            "nl", "Niederländisch", "pt", "Portugiesisch", "pl", "Polnisch", "sv", "Schwedisch", "da", "Dänisch");

    private static final Map<String, String> CODES = new LinkedHashMap<>();

    static {
        alias("de", "deutsch", "german", "de");
        alias("en", "englisch", "english", "en");
        alias("fr", "französisch", "franzosisch", "french", "français", "francais", "fr");
        alias("es", "spanisch", "spanish", "español", "espanol", "es");
        alias("it", "italienisch", "italian", "italiano", "it");
        alias("nl", "niederländisch", "niederlandisch", "dutch", "nederlands", "nl");
        alias("pt", "portugiesisch", "portuguese", "português", "portugues", "pt");
        alias("pl", "polnisch", "polish", "polski", "pl");
        alias("sv", "schwedisch", "swedish", "svenska", "sv");
        alias("da", "dänisch", "danisch", "danish", "dansk", "da");
    }

    private LanguageGuess() {
    }

    private static void alias(String code, String... names) {
        for (String name : names) {
            CODES.put(Normalizer.normalize(name, Normalizer.Form.NFC), code);
        }
    }

    /** ISO-639-1-Code der Sprache oder {@code null}, wenn der Text zu kurz oder nicht eindeutig ist. */
    public static String detect(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String sample = text.length() > MAX_CHARS ? text.substring(0, MAX_CHARS) : text;
        Map<String, Integer> hits = new LinkedHashMap<>();
        int words = 0;
        // Zerlegte Umlaute (u + Trema) zusammensetzen, sonst zerfällt „für“ in zwei Wörter
        Matcher m = WORD.matcher(Normalizer.normalize(sample, Normalizer.Form.NFC).toLowerCase(Locale.ROOT));
        while (m.find()) {
            words++;
            String word = m.group();
            for (Map.Entry<String, Set<String>> e : STOPWORDS.entrySet()) {
                if (e.getValue().contains(word)) {
                    hits.merge(e.getKey(), 1, Integer::sum);
                }
            }
        }
        if (words < MIN_WORDS) {
            return null;
        }
        String best = null;
        int bestHits = 0;
        int second = 0;
        for (Map.Entry<String, Integer> e : hits.entrySet()) {
            if (e.getValue() > bestHits) {
                second = bestHits;
                bestHits = e.getValue();
                best = e.getKey();
            } else if (e.getValue() > second) {
                second = e.getValue();
            }
        }
        if (bestHits < MIN_HITS || bestHits < second * 1.3) {
            return null;
        }
        return best;
    }

    /** Code zur Ausgabesprache aus den Einstellungen („Deutsch“, „English“, „fr“ …), sonst {@code null}. */
    public static String code(String languageName) {
        if (languageName == null) {
            return null;
        }
        return CODES.get(Normalizer.normalize(languageName.strip().toLowerCase(Locale.ROOT), Normalizer.Form.NFC));
    }

    /** Deutscher Name zu einem Code, für die Oberfläche. */
    public static String name(String code) {
        return code == null ? null : NAMES.getOrDefault(code, code);
    }
}
