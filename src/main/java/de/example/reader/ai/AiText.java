package de.example.reader.ai;

import de.example.reader.domain.Article;
import org.jsoup.Jsoup;

/** Klartext aus Artikeln für Prompts und Embeddings. */
public final class AiText {

    /** Zeichen des Inhalts, die in ein Embedding eingehen (FA-K.2). */
    public static final int EMBEDDING_CONTENT_CHARS = 2000;

    private AiText() {
    }

    public static String plain(String html) {
        if (html == null || html.isBlank()) {
            return "";
        }
        return Jsoup.parse(html).text().strip();
    }

    /**
     * Titel, Zusammenfassung und die ersten 2.000 Zeichen des Inhalts. Beginnt der Inhalt mit der
     * Zusammenfassung (häufig bei Feeds), steht sie nur einmal drin.
     */
    public static String forEmbedding(Article a) {
        StringBuilder text = new StringBuilder();
        if (a.getTitle() != null) {
            text.append(a.getTitle().strip()).append("\n\n");
        }
        String summary = plain(a.getSummary());
        String content = plain(a.getContent());
        String prefix = summary.length() > 80 ? summary.substring(0, 80) : summary;
        if (!summary.isEmpty() && !content.startsWith(prefix)) {
            text.append(summary).append("\n\n");
        }
        text.append(truncate(content, EMBEDDING_CONTENT_CHARS));
        String result = text.toString().strip();
        return result.isEmpty() ? (a.getLink() == null ? "(leer)" : a.getLink()) : result;
    }

    public static String truncate(String text, int max) {
        if (text.length() <= max) {
            return text;
        }
        int cut = text.lastIndexOf(' ', max);
        return text.substring(0, cut > max * 0.8 ? cut : max);
    }

    /** Normiert einen Vektor auf Länge 1, damit das Skalarprodukt der Kosinus-Ähnlichkeit entspricht. */
    public static float[] normalize(float[] vector) {
        double sum = 0;
        for (float v : vector) {
            sum += (double) v * v;
        }
        double norm = Math.sqrt(sum);
        float[] out = new float[vector.length];
        if (norm == 0) {
            return out;
        }
        for (int i = 0; i < vector.length; i++) {
            out[i] = (float) (vector[i] / norm);
        }
        return out;
    }

    public static double dot(float[] a, float[] b) {
        double sum = 0;
        int n = Math.min(a.length, b.length);
        for (int i = 0; i < n; i++) {
            sum += (double) a[i] * b[i];
        }
        return sum;
    }
}
