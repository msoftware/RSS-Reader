package de.example.reader.search;

import org.hibernate.search.backend.lucene.analysis.LuceneAnalysisConfigurationContext;
import org.hibernate.search.backend.lucene.analysis.LuceneAnalysisConfigurer;

/**
 * Analyzer für deutsche Texte (FA-7.2): Kleinschreibung, Normalisierung von Umlauten
 * (ä/ae → a, ö/oe → o, ü/ue → u, ß → ss) und leichtes Stemming.
 */
public class GermanAnalysisConfigurer implements LuceneAnalysisConfigurer {

    public static final String GERMAN = "german";
    public static final String GERMAN_HTML = "germanHtml";

    @Override
    public void configure(LuceneAnalysisConfigurationContext context) {
        context.analyzer(GERMAN).custom()
                .tokenizer("standard")
                .tokenFilter("lowercase")
                .tokenFilter("germanNormalization")
                .tokenFilter("germanLightStem");

        // Wie GERMAN, entfernt aber vorher HTML-Tags aus dem Inhalt
        context.analyzer(GERMAN_HTML).custom()
                .tokenizer("standard")
                .charFilter("htmlStrip")
                .tokenFilter("lowercase")
                .tokenFilter("germanNormalization")
                .tokenFilter("germanLightStem");
    }
}
