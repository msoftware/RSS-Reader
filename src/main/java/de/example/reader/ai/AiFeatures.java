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
        /* FA-K.8 */ boolean digest) {

    public static final AiFeatures NONE = new AiFeatures(false, false, false, false, false, false, false);

    /** Fehlende Schalter im JSON gelten als aus. */
    @JsonCreator
    static AiFeatures fromJson(@JsonProperty("embeddings") Boolean embeddings,
                               @JsonProperty("summary") Boolean summary,
                               @JsonProperty("duplicates") Boolean duplicates,
                               @JsonProperty("semanticSearch") Boolean semanticSearch,
                               @JsonProperty("similar") Boolean similar,
                               @JsonProperty("folderSuggestions") Boolean folderSuggestions,
                               @JsonProperty("digest") Boolean digest) {
        return new AiFeatures(on(embeddings), on(summary), on(duplicates), on(semanticSearch), on(similar),
                on(folderSuggestions), on(digest));
    }

    private static boolean on(Boolean value) {
        return value != null && value;
    }
}
