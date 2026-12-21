package de.example.reader.ai;

import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Vektor-Teil der Suche „Nach Bedeutung“ (FA-K.5). */
@Service
public class SemanticSearch {

    static final int QUERY_CACHE_SIZE = 100;
    /**
     * Reine Vektor-Treffer brauchen mindestens diese Ähnlichkeit, sonst liefert die Suche immer die
     * nächsten Artikel, auch völlig unpassende.
     */
    static final double MIN_SIMILARITY = 0.25;
    /** … und mindestens diesen Anteil der Ähnlichkeit des besten Treffers (Modelle streuen verschieden). */
    static final double MIN_RELATIVE_TO_BEST = 0.75;

    private final AiGateway gateway;
    private final VectorIndex index;
    private final RelatedService related;
    /** Letzte Suchvektoren, damit Blättern keine neuen Aufrufe kostet. */
    private final Map<String, float[]> queryCache = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, float[]> eldest) {
            return size() > QUERY_CACHE_SIZE;
        }
    };

    public SemanticSearch(AiGateway gateway, VectorIndex index, RelatedService related) {
        this.gateway = gateway;
        this.index = index;
        this.related = related;
    }

    /** Grund, warum die Suche nach Bedeutung gerade nicht geht, sonst {@code null}. */
    public String unavailableReason() {
        AiSettings s = gateway.settings();
        return related.vectorReason(s, s.features().semanticSearch(), "Die Suche nach Bedeutung");
    }

    /**
     * Artikel-IDs der bis zu {@code k} nächsten Vektoren zur Suchanfrage, ähnlichste zuerst; zu weit
     * entfernte fallen weg.
     */
    public List<Long> nearest(String query, Collection<Long> feedIds, int k) {
        List<VectorIndex.Hit> hits = index.nearestHits(queryVector(query), k,
                new VectorIndex.Filter(feedIds, null, null, null, null));
        return relevant(hits);
    }

    /** Normierter Vektor einer Suchanfrage oder Frage; die letzten 100 bleiben im Speicher. */
    public float[] queryVector(String query) {
        AiSettings s = gateway.settings();
        String key = s.embeddingModel() + '|' + s.embeddingDimensions() + '|' + query;
        float[] vector;
        synchronized (queryCache) {
            vector = queryCache.get(key);
        }
        if (vector == null) {
            vector = AiText.normalize(gateway.embed(s, List.of(query)).vectors().getFirst());
            synchronized (queryCache) {
                queryCache.put(key, vector);
            }
        }
        return vector;
    }

    /** Treffer, die nah genug an der Anfrage liegen; die Liste ist nach Ähnlichkeit absteigend sortiert. */
    public static List<Long> relevant(List<VectorIndex.Hit> hits) {
        if (hits.isEmpty()) {
            return List.of();
        }
        double min = Math.max(MIN_SIMILARITY, hits.getFirst().similarity() * MIN_RELATIVE_TO_BEST);
        return hits.stream().filter(h -> h.similarity() >= min).map(VectorIndex.Hit::articleId).toList();
    }
}
