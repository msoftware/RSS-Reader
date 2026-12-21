package de.example.reader.ai;

import de.example.reader.domain.ArticleEmbedding;
import de.example.reader.domain.RankingModel;
import de.example.reader.repository.ArticleEmbeddingRepository;
import de.example.reader.repository.RankingModelRepository;
import de.example.reader.repository.ReadingSignalRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * „Wichtig für dich“ (FA-K.9): eine logistische Regression auf Embedding und Abo, trainiert aus den Lesesignalen.
 * Positiv sind Artikel mit Stern, gespeicherte, im Original geöffnete und in der kompakten Ansicht aufgeklappte,
 * negativ nur überscrollte. Läuft lokal, ohne Chat-Modell; der Score steht in {@code article.rank_score}.
 */
@Service
public class RankingService {

    /** Zustand für die Oberfläche; {@code reason} erklärt, warum die Sortierung (noch) nicht geht. */
    public record Status(int positives, int negatives, int minPositives, Instant trainedAt, String reason) {
    }

    /** Geladenes Modell im Speicher. */
    record Model(String embeddingModel, float[] weights, Map<Long, Double> feedBias, double bias, Instant trainedAt) {

        double score(float[] vector, Long feedId) {
            double z = bias + AiText.dot(weights, vector) + (feedId == null ? 0 : feedBias.getOrDefault(feedId, 0.0));
            return 1.0 / (1.0 + Math.exp(-z));
        }
    }

    /** Ein Trainingsbeispiel. */
    record Sample(float[] vector, Long feedId, boolean positive) {
    }

    static final int MIN_POSITIVES = 50;
    static final int MIN_NEGATIVES = 10;
    static final int MAX_PER_CLASS = 5_000;
    static final int EPOCHS = 300;
    static final double LEARNING_RATE = 2.0;
    static final double L2 = 1e-4;
    static final double FEED_L2 = 1e-3;
    static final int PAGE = 1_000;

    private static final Logger log = LoggerFactory.getLogger(RankingService.class);

    private final ReadingSignalRepository signals;
    private final ArticleEmbeddingRepository embeddings;
    private final RankingModelRepository models;
    private final AiSettingsService settings;
    private final RelatedService related;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final JsonMapper json;
    private final Clock clock;
    private volatile Model current;
    private volatile boolean loaded;

    public RankingService(ReadingSignalRepository signals, ArticleEmbeddingRepository embeddings,
                          RankingModelRepository models, AiSettingsService settings, RelatedService related,
                          JdbcTemplate jdbc, TransactionTemplate tx, JsonMapper json, Clock clock) {
        this.signals = signals;
        this.embeddings = embeddings;
        this.models = models;
        this.settings = settings;
        this.related = related;
        this.jdbc = jdbc;
        this.tx = tx;
        this.json = json;
        this.clock = clock;
    }

    public Status status() {
        AiSettings s = settings.get();
        List<ReadingSignalRepository.Label> labels = tx.execute(st -> signals.labels());
        int positives = (int) labels.stream().filter(ReadingSignalRepository.Label::positive).count();
        int negatives = labels.size() - positives;
        Model m = model();
        return new Status(positives, negatives, MIN_POSITIVES, m == null ? null : m.trainedAt(),
                reason(s, m, positives));
    }

    /** Warum die Sortierung „Wichtig für dich“ gerade nicht geht, sonst {@code null}. */
    public String unavailableReason() {
        AiSettings s = settings.get();
        Model m = model();
        String base = related.vectorReason(s, s.features().ranking(), "„Wichtig für dich“");
        if (base != null) {
            return base;
        }
        return m == null || !m.embeddingModel().equals(modelKey(s)) ? reason(s, m, -1) : null;
    }

    private String reason(AiSettings s, Model m, int positives) {
        String base = related.vectorReason(s, s.features().ranking(), "„Wichtig für dich“");
        if (base != null) {
            return base;
        }
        if (m != null && m.embeddingModel().equals(modelKey(s))) {
            return null;
        }
        if (positives >= 0 && positives < MIN_POSITIVES) {
            return "Noch zu wenige Signale: " + positives + " von " + MIN_POSITIVES
                    + " Artikeln mit Stern, gespeichert, im Original geöffnet oder aufgeklappt.";
        }
        return m == null ? "Noch nicht trainiert. Das geschieht nachts oder über „Jetzt trainieren“."
                : "Das Embedding-Modell wurde geändert. Das Ranking wird nachts neu trainiert.";
    }

    /**
     * Trainiert das Modell neu und berechnet danach alle Scores. Liefert den Zustand danach; reicht die Datenlage
     * nicht, bleibt das alte Modell und {@code reason} sagt, warum.
     */
    public synchronized Status train() {
        AiSettings s = settings.get();
        String base = related.vectorReason(s, s.features().ranking(), "„Wichtig für dich“");
        if (base != null) {
            return withReason(base);
        }
        List<Sample> samples = samples(s);
        long positives = samples.stream().filter(Sample::positive).count();
        long negatives = samples.size() - positives;
        if (positives < MIN_POSITIVES) {
            return withReason("Noch zu wenige Signale: " + positives + " von " + MIN_POSITIVES
                    + " Artikeln mit Stern, gespeichert, im Original geöffnet oder aufgeklappt (mit Embedding).");
        }
        if (negatives < MIN_NEGATIVES) {
            return withReason("Noch zu wenige überscrollte Artikel: " + negatives + " von " + MIN_NEGATIVES + ".");
        }
        long start = System.nanoTime();
        Model trained = fit(samples, modelKey(s), clock.instant());
        String feedBias = json.writeValueAsString(trained.feedBias());
        tx.executeWithoutResult(st -> {
            RankingModel row = models.findById(RankingModel.ID).orElse(null);
            if (row == null) {
                models.save(new RankingModel(trained.embeddingModel(), trained.weights(), feedBias, trained.bias(),
                        (int) positives, (int) negatives, trained.trainedAt()));
            } else {
                row.update(trained.embeddingModel(), trained.weights(), feedBias, trained.bias(), (int) positives,
                        (int) negatives, trained.trainedAt());
            }
        });
        current = trained;
        loaded = true;
        int scored = rescoreAll(trained, s);
        log.info("Ranking trainiert: {} positive, {} negative Beispiele, {} Artikel bewertet, {} ms", positives,
                negatives, scored, (System.nanoTime() - start) / 1_000_000);
        return status();
    }

    /** Bewertet neue Artikel, sobald ihr Embedding da ist. */
    public void score(Collection<Long> articleIds) {
        AiSettings s = settings.get();
        Model m = model();
        if (articleIds.isEmpty() || m == null || !s.features().ranking() || !m.embeddingModel().equals(modelKey(s))) {
            return;
        }
        List<ArticleEmbedding> vectors = tx.execute(st ->
                embeddings.findCurrent(articleIds, s.embeddingModel(), s.embeddingDimensions()));
        write(m, vectors);
    }

    private Status withReason(String reason) {
        Status now = status();
        return new Status(now.positives(), now.negatives(), now.minPositives(), now.trainedAt(), reason);
    }

    private List<Sample> samples(AiSettings s) {
        List<ReadingSignalRepository.Label> labels = tx.execute(st -> signals.labels());
        List<Long> positiveIds = newest(labels, true);
        List<Long> negativeIds = newest(labels, false);
        List<Sample> samples = new ArrayList<>();
        for (List<Long> ids : List.of(positiveIds, negativeIds)) {
            boolean positive = ids == positiveIds;
            for (int i = 0; i < ids.size(); i += PAGE) {
                List<Long> chunk = ids.subList(i, Math.min(ids.size(), i + PAGE));
                List<ArticleEmbedding> vectors = tx.execute(st ->
                        embeddings.findCurrent(chunk, s.embeddingModel(), s.embeddingDimensions()));
                vectors.forEach(e -> samples.add(new Sample(e.getVector(), e.getFeedId(), positive)));
            }
        }
        return samples;
    }

    /** Die neuesten IDs einer Klasse (höhere ID = später gespeichert), höchstens {@link #MAX_PER_CLASS}. */
    private static List<Long> newest(List<ReadingSignalRepository.Label> labels, boolean positive) {
        return labels.stream().filter(l -> l.positive() == positive).map(ReadingSignalRepository.Label::articleId)
                .sorted(Comparator.reverseOrder()).limit(MAX_PER_CLASS).toList();
    }

    /**
     * Gradientenabstieg über alle Beispiele. Beide Klassen zählen gleich viel, egal wie viele Beispiele sie haben;
     * L2-Regularisierung hält Gewichte klein, damit seltene Abos nicht alles bestimmen.
     */
    static Model fit(List<Sample> samples, String embeddingModel, Instant now) {
        int n = samples.size();
        int d = samples.getFirst().vector().length;
        long positives = samples.stream().filter(Sample::positive).count();
        double positiveWeight = n / (2.0 * positives);
        double negativeWeight = n / (2.0 * (n - positives));
        double[] w = new double[d];
        double bias = 0;
        Map<Long, Double> feedBias = new HashMap<>();
        for (int epoch = 0; epoch < EPOCHS; epoch++) {
            double[] gw = new double[d];
            double gb = 0;
            Map<Long, Double> gf = new HashMap<>();
            for (Sample sample : samples) {
                float[] x = sample.vector();
                double z = bias + (sample.feedId() == null ? 0 : feedBias.getOrDefault(sample.feedId(), 0.0));
                for (int j = 0; j < d; j++) {
                    z += w[j] * x[j];
                }
                double p = 1.0 / (1.0 + Math.exp(-z));
                double err = (p - (sample.positive() ? 1 : 0)) * (sample.positive() ? positiveWeight : negativeWeight);
                for (int j = 0; j < d; j++) {
                    gw[j] += err * x[j];
                }
                gb += err;
                if (sample.feedId() != null) {
                    gf.merge(sample.feedId(), err, Double::sum);
                }
            }
            for (int j = 0; j < d; j++) {
                w[j] -= LEARNING_RATE * (gw[j] / n + L2 * w[j]);
            }
            bias -= LEARNING_RATE * gb / n;
            for (Map.Entry<Long, Double> g : gf.entrySet()) {
                double old = feedBias.getOrDefault(g.getKey(), 0.0);
                feedBias.put(g.getKey(), old - LEARNING_RATE * (g.getValue() / n + FEED_L2 * old));
            }
        }
        float[] weights = new float[d];
        for (int j = 0; j < d; j++) {
            weights[j] = (float) w[j];
        }
        return new Model(embeddingModel, weights, feedBias, bias, now);
    }

    private int rescoreAll(Model m, AiSettings s) {
        jdbc.update("update article set rank_score = null where rank_score is not null");
        int count = 0;
        long after = 0;
        while (true) {
            long from = after;
            List<ArticleEmbedding> page = tx.execute(st ->
                    embeddings.findPageAfter(from, s.embeddingModel(), s.embeddingDimensions(), Limit.of(PAGE)));
            if (page.isEmpty()) {
                return count;
            }
            write(m, page);
            count += page.size();
            after = page.getLast().getArticleId();
        }
    }

    private void write(Model m, List<ArticleEmbedding> vectors) {
        if (vectors.isEmpty()) {
            return;
        }
        List<Object[]> args = new ArrayList<>(vectors.size());
        for (ArticleEmbedding e : vectors) {
            args.add(new Object[]{m.score(e.getVector(), e.getFeedId()), e.getArticleId()});
        }
        jdbc.batchUpdate("update article set rank_score = ? where id = ?", args);
    }

    private Model model() {
        if (!loaded) {
            synchronized (this) {
                if (!loaded) {
                    current = tx.execute(st -> models.findById(RankingModel.ID).map(this::toModel).orElse(null));
                    loaded = true;
                }
            }
        }
        return current;
    }

    private Model toModel(RankingModel row) {
        Map<String, Double> raw = json.readValue(row.getFeedBias(), new TypeReference<Map<String, Double>>() {
        });
        Map<Long, Double> feedBias = new HashMap<>();
        raw.forEach((k, v) -> feedBias.put(Long.parseLong(k), v));
        return new Model(row.getModel(), row.getWeights(), feedBias, row.getBias(), row.getTrainedAt());
    }

    /** Modell und Dimension in einem Wert: Ändert sich eins davon, passt das Ranking nicht mehr. */
    private static String modelKey(AiSettings s) {
        return s.embeddingModel() + "|" + s.embeddingDimensions();
    }
}
