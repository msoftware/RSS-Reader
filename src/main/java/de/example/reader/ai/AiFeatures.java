package de.example.reader.ai;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;

/** Ein Schalter je Funktion FA-K.x; alle standardmäßig aus. */
public record AiFeatures(
        /* FA-K.2 */ boolean embeddings,
        /* FA-K.3 */ boolean summary,
        /* FA-K.4 */ boolean duplicates,
        /* FA-K.5 */ boolean semanticSearch,
        /* FA-K.6 */ boolean similar,
        /* FA-K.7 */ boolean folderSuggestions,
        /* FA-K.8 */ boolean digest,
        /* FA-K.9 */ boolean ranking,
        /* FA-K.10 */ boolean ask,
        /* FA-K.11 */ boolean filterRules,
        /* FA-K.12 */ boolean translation,
        /* FA-K.13 */ boolean readAloud,
        /* YouTube: Transkript neuer Videos zusammenfassen */ boolean videoSummaries,
        /* Einschätzung, ob ein Artikel von einer KI geschrieben wurde */ boolean authorship) {

    public static final AiFeatures NONE = new AiFeatures(false, false, false, false, false, false, false, false, false,
            false, false, false, false, false);
    /** Alle Funktionen an, für Tests. */
    public static final AiFeatures ALL = new AiFeatures(true, true, true, true, true, true, true, true, true, true, true,
            true, true, true);

    /** Nur die Funktionen der Stufen 1 und 2 (FA-K.2 bis FA-K.8). */
    public AiFeatures(boolean embeddings, boolean summary, boolean duplicates, boolean semanticSearch, boolean similar,
                      boolean folderSuggestions, boolean digest) {
        this(embeddings, summary, duplicates, semanticSearch, similar, folderSuggestions, digest, false, false, false,
                false, false, false);
    }

    /** Alle Funktionen bis Stufe 3, ohne Video-Zusammenfassungen. */
    public AiFeatures(boolean embeddings, boolean summary, boolean duplicates, boolean semanticSearch, boolean similar,
                      boolean folderSuggestions, boolean digest, boolean ranking, boolean ask, boolean filterRules,
                      boolean translation, boolean readAloud) {
        this(embeddings, summary, duplicates, semanticSearch, similar, folderSuggestions, digest, ranking, ask,
                filterRules, translation, readAloud, false);
    }

    /** Alle Funktionen bis zu den Video-Zusammenfassungen, ohne KI-Einschätzung. */
    public AiFeatures(boolean embeddings, boolean summary, boolean duplicates, boolean semanticSearch, boolean similar,
                      boolean folderSuggestions, boolean digest, boolean ranking, boolean ask, boolean filterRules,
                      boolean translation, boolean readAloud, boolean videoSummaries) {
        this(embeddings, summary, duplicates, semanticSearch, similar, folderSuggestions, digest, ranking, ask,
                filterRules, translation, readAloud, videoSummaries, false);
    }

    /** Fehlende Schalter im JSON gelten als aus. */
    @JsonCreator
    static AiFeatures fromJson(@JsonProperty("embeddings") Boolean embeddings,
                               @JsonProperty("summary") Boolean summary,
                               @JsonProperty("duplicates") Boolean duplicates,
                               @JsonProperty("semanticSearch") Boolean semanticSearch,
                               @JsonProperty("similar") Boolean similar,
                               @JsonProperty("folderSuggestions") Boolean folderSuggestions,
                               @JsonProperty("digest") Boolean digest,
                               @JsonProperty("ranking") Boolean ranking,
                               @JsonProperty("ask") Boolean ask,
                               @JsonProperty("filterRules") Boolean filterRules,
                               @JsonProperty("translation") Boolean translation,
                               @JsonProperty("readAloud") Boolean readAloud,
                               @JsonProperty("videoSummaries") Boolean videoSummaries,
                               @JsonProperty("authorship") Boolean authorship) {
        return new AiFeatures(on(embeddings), on(summary), on(duplicates), on(semanticSearch), on(similar),
                on(folderSuggestions), on(digest), on(ranking), on(ask), on(filterRules), on(translation),
                on(readAloud), on(videoSummaries), on(authorship));
    }

    private static boolean on(Boolean value) {
        return value != null && value;
    }
}
