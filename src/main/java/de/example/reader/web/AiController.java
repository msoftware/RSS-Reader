package de.example.reader.web;

import de.example.reader.ai.AiException;
import de.example.reader.ai.AiFeatures;
import de.example.reader.ai.AiGateway;
import de.example.reader.ai.AiSettings;
import de.example.reader.ai.AiSettingsService;
import de.example.reader.ai.AiSettingsUpdate;
import de.example.reader.ai.AskService;
import de.example.reader.ai.AuthorshipService;
import de.example.reader.ai.DigestService;
import de.example.reader.ai.EmbeddingService;
import de.example.reader.ai.LanguageGuess;
import de.example.reader.ai.Prompts;
import de.example.reader.ai.RankingService;
import de.example.reader.ai.RelatedService;
import de.example.reader.ai.SignalService;
import de.example.reader.ai.SummaryService;
import de.example.reader.ai.TranslationService;
import de.example.reader.ai.VectorIndex;
import de.example.reader.domain.AiUsage;
import de.example.reader.domain.ReadingSignalType;
import de.example.reader.service.ApiException;
import de.example.reader.video.VideoSummaryService;
import de.example.reader.web.dto.AiSettingsDto;
import de.example.reader.web.dto.AiStatusDto;
import de.example.reader.web.dto.Requests;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** KI-Erweiterungen (Abschnitt 9). */
@RestController
@RequestMapping("/api/ai")
public class AiController {

    public record SummaryDto(String summary, String model, Instant createdAt, boolean cached) {
        static SummaryDto of(SummaryService.Summary s) {
            return new SummaryDto(s.text(), s.model(), s.createdAt(), s.cached());
        }
    }

    public record TranslationDto(String translation, String model, Instant createdAt, boolean cached,
                                 boolean truncated) {
        static TranslationDto of(TranslationService.Translation t) {
            return new TranslationDto(t.text(), t.model(), t.createdAt(), t.cached(), t.truncated());
        }
    }

    public record AnswerDto(String answer, List<AskService.Source> sources, String model, Instant createdAt,
                            boolean cached) {
        static AnswerDto of(AskService.Answer a) {
            return new AnswerDto(a.text(), a.sources(), a.model(), a.createdAt(), a.cached());
        }
    }

    private static final Logger log = LoggerFactory.getLogger(AiController.class);

    private final AiSettingsService settings;
    private final AiGateway gateway;
    private final EmbeddingService embeddings;
    private final SummaryService summaries;
    private final RelatedService related;
    private final DigestService digests;
    private final TranslationService translations;
    private final AskService asks;
    private final SignalService signals;
    private final RankingService ranking;
    private final VideoSummaryService videos;
    private final AuthorshipService authorship;
    private final VectorIndex index;
    private final Prompts prompts;
    private final JsonMapper jsonMapper;
    private final ExecutorService streams = Executors.newVirtualThreadPerTaskExecutor();

    public AiController(AiSettingsService settings, AiGateway gateway, EmbeddingService embeddings,
                        SummaryService summaries, RelatedService related, DigestService digests,
                        TranslationService translations, AskService asks, SignalService signals,
                        RankingService ranking, VideoSummaryService videos, AuthorshipService authorship,
                        VectorIndex index, Prompts prompts, JsonMapper jsonMapper) {
        this.settings = settings;
        this.gateway = gateway;
        this.embeddings = embeddings;
        this.summaries = summaries;
        this.related = related;
        this.digests = digests;
        this.translations = translations;
        this.asks = asks;
        this.signals = signals;
        this.ranking = ranking;
        this.videos = videos;
        this.authorship = authorship;
        this.index = index;
        this.prompts = prompts;
        this.jsonMapper = jsonMapper;
    }

    @PreDestroy
    void shutdown() {
        streams.shutdownNow();
    }

    @GetMapping("/settings")
    public AiSettingsDto getSettings() {
        return AiSettingsDto.of(settings.get());
    }

    @PutMapping("/settings")
    public AiSettingsDto updateSettings(@RequestBody AiSettingsUpdate update) {
        return AiSettingsDto.of(settings.update(update));
    }

    @PostMapping("/test")
    public AiGateway.TestResult test() {
        return gateway.testConnection(prompts.template("test"));
    }

    @GetMapping("/models")
    public List<String> models(@RequestParam(defaultValue = "chat") String endpoint) {
        return gateway.models(endpoint.equals("embedding"));
    }

    @GetMapping("/status")
    public AiStatusDto status() {
        AiSettings s = settings.get();
        AiGateway.Availability availability = gateway.availability(s);
        AiFeatures f = s.features();
        Map<String, AiStatusDto.Feature> features = new LinkedHashMap<>();
        features.put("embeddings", new AiStatusDto.Feature(f.embeddings(), availability.embeddingReason()));
        features.put("summary", chatFeature(f.summary(), availability, "Die Zusammenfassung"));
        features.put("digest", chatFeature(f.digest(), availability, "Der Digest"));
        features.put("duplicates", vectorFeature(s, f.duplicates(), "Dubletten bündeln"));
        features.put("semanticSearch", vectorFeature(s, f.semanticSearch(), "Die Suche nach Bedeutung"));
        features.put("similar", vectorFeature(s, f.similar(), "Ähnliche Artikel"));
        features.put("folderSuggestions", vectorFeature(s, f.folderSuggestions(), "Ordnervorschläge"));
        features.put("ranking", new AiStatusDto.Feature(f.ranking(), ranking.unavailableReason()));
        features.put("ask", chatFeature(f.ask(), availability, "Fragen"));
        features.put("filterRules", chatFeature(f.filterRules(), availability, "KI-Bedingungen"));
        features.put("translation", chatFeature(f.translation(), availability, "Die Übersetzung"));
        features.put("authorship", chatFeature(f.authorship(), availability, "Die KI-Einschätzung"));
        // Vorlesen läuft im Browser und braucht keinen Anbieter (FA-K.13)
        features.put("readAloud", new AiStatusDto.Feature(f.readAloud(),
                f.readAloud() ? null : "Vorlesen: in den KI-Einstellungen ausgeschaltet."));
        features.put("videoSummaries", new AiStatusDto.Feature(f.videoSummaries(), videos.unavailableReason(s)));
        EmbeddingService.Progress progress = embeddings.progress(s);
        AiUsage usage = gateway.usageToday();
        RankingService.Status rank = ranking.status();
        return new AiStatusDto(s.enabled(), features,
                s.embeddingModel() != null && s.embeddingDimensions() != index.dimension(),
                new AiStatusDto.Embeddings(progress.done(), progress.total(), progress.running(), progress.error()),
                new AiStatusDto.Usage(usage.getChatRequests(), s.dailyChatLimit(), usage.getEmbeddingRequests(),
                        usage.getTokensIn(), usage.getTokensOut()),
                LanguageGuess.code(s.language()),
                new AiStatusDto.Ranking(rank.positives(), rank.negatives(), rank.minPositives(), rank.trainedAt()));
    }

    private static AiStatusDto.Feature chatFeature(boolean on, AiGateway.Availability availability, String label) {
        String reason = availability.chatReason() != null ? availability.chatReason()
                : on ? null : label + ": in den KI-Einstellungen ausgeschaltet.";
        return new AiStatusDto.Feature(on, reason);
    }

    private AiStatusDto.Feature vectorFeature(AiSettings s, boolean on, String label) {
        return new AiStatusDto.Feature(on, related.vectorReason(s, on, label));
    }

    /** Gespeicherte Zusammenfassung ohne Aufruf beim Anbieter; 204, wenn es keine gibt. */
    @GetMapping(value = "/articles/{id}/summary", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<SummaryDto> cachedSummary(@PathVariable Long id) {
        return summaries.cached(id).map(s -> ResponseEntity.ok(SummaryDto.of(s)))
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    /**
     * Zusammenfassung als Server-Sent Events (FA-K.3): {@code delta} mit Textstücken, am Ende {@code done}
     * mit dem ganzen Text oder {@code failure} mit einer Meldung.
     */
    @GetMapping(value = "/articles/{id}/summary", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamSummary(@PathVariable Long id) {
        return stream("Zusammenfassung", sender -> {
            SummaryService.Summary summary = summaries.summarize(id, delta -> sender.send("delta", Map.of("text", delta)));
            sender.send("done", SummaryDto.of(summary));
        });
    }

    /** Führt {@code work} in einem eigenen Thread aus; Fehler enden als Ereignis {@code failure}. */
    private SseEmitter stream(String label, Consumer<StreamSender> work) {
        long timeout = (settings.get().chatTimeoutSeconds() + 60) * 1000L;
        SseEmitter emitter = new SseEmitter(timeout);
        StreamSender sender = new StreamSender(emitter);
        streams.execute(() -> {
            try {
                work.accept(sender);
            } catch (AiException | ApiException e) {
                sender.send("failure", Map.of("message", e.getMessage()));
            } catch (RuntimeException e) {
                log.error("{} fehlgeschlagen", label, e);
                sender.send("failure", Map.of("message", "Interner Fehler. Bitte später erneut versuchen."));
            } finally {
                sender.complete();
            }
        });
        return emitter;
    }

    /** Gespeicherte Übersetzung ohne Aufruf beim Anbieter; 204, wenn es keine gibt (FA-K.12). */
    @GetMapping(value = "/articles/{id}/translation", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<TranslationDto> cachedTranslation(@PathVariable Long id) {
        return translations.cached(id).map(t -> ResponseEntity.ok(TranslationDto.of(t)))
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    /** Übersetzung als Server-Sent Events, Ereignisse wie bei der Zusammenfassung (FA-K.12). */
    @GetMapping(value = "/articles/{id}/translation", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamTranslation(@PathVariable Long id) {
        return stream("Übersetzung", sender -> {
            TranslationService.Translation t = translations.translate(id,
                    delta -> sender.send("delta", Map.of("text", delta)));
            sender.send("done", TranslationDto.of(t));
        });
    }

    /**
     * Frage an die eigenen Artikel als Server-Sent Events (FA-K.10): zuerst {@code sources} mit den nummerierten
     * Quellen, dann {@code delta}, am Ende {@code done} oder {@code failure}.
     */
    @PostMapping(value = "/ask", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter ask(@RequestBody Requests.Ask request) {
        String question = request == null ? null : request.question();
        return stream("Frage", sender -> {
            AskService.Answer answer = asks.ask(question, sources -> sender.send("sources", sources),
                    delta -> sender.send("delta", Map.of("text", delta)));
            sender.send("done", AnswerDto.of(answer));
        });
    }

    /** Lesesignale für „Wichtig für dich“ (FA-K.9); ohne eingeschaltete Funktion werden sie verworfen. */
    @PostMapping(value = "/signals", consumes = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Integer> signals(@RequestBody Requests.Signals request) {
        if (request == null || request.signals() == null) {
            throw ApiException.badRequest("signals fehlt.");
        }
        if (request.signals().size() > SignalService.MAX_SIGNALS) {
            throw ApiException.badRequest("Höchstens " + SignalService.MAX_SIGNALS + " Signale je Anfrage.");
        }
        Map<ReadingSignalType, List<Long>> byType = new EnumMap<>(ReadingSignalType.class);
        for (Requests.Signal signal : request.signals()) {
            if (signal == null || signal.articleId() == null || signal.type() == null) {
                throw ApiException.badRequest("Jedes Signal braucht articleId und type.");
            }
            ReadingSignalType type;
            try {
                type = ReadingSignalType.valueOf(signal.type());
            } catch (IllegalArgumentException e) {
                throw ApiException.badRequest("Unbekannter Signaltyp: " + signal.type());
            }
            byType.computeIfAbsent(type, t -> new ArrayList<>()).add(signal.articleId());
        }
        int recorded = 0;
        for (Map.Entry<ReadingSignalType, List<Long>> e : byType.entrySet()) {
            recorded += signals.record(e.getValue(), e.getKey());
        }
        return Map.of("recorded", recorded);
    }

    /** Dasselbe per {@code navigator.sendBeacon} beim Verlassen der Seite. */
    @PostMapping(value = "/signals", consumes = MediaType.TEXT_PLAIN_VALUE)
    public Map<String, Integer> signalsBeacon(@RequestBody String body) {
        try {
            return signals(jsonMapper.readValue(body, Requests.Signals.class));
        } catch (JacksonException e) {
            throw ApiException.badRequest("Ungültiger Request-Body.");
        }
    }

    /** „Jetzt trainieren“ für „Wichtig für dich“ (FA-K.9); sonst trainiert das Modell nachts. */
    @PostMapping("/ranking/train")
    public RankingService.Status trainRanking() {
        return ranking.train();
    }

    @GetMapping("/articles/{id}/similar")
    public List<RelatedService.SimilarArticle> similar(@PathVariable Long id) {
        return related.similar(id);
    }

    /** Gespeicherte KI-Einschätzung ohne Aufruf beim Anbieter; 204, wenn es keine gibt. */
    @GetMapping("/articles/{id}/authorship")
    public ResponseEntity<AuthorshipService.Assessment> cachedAuthorship(@PathVariable Long id) {
        return authorship.cached(id).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    /** Schätzt ein, wie wahrscheinlich der Artikel von einer KI geschrieben wurde. */
    @PostMapping("/articles/{id}/authorship")
    public AuthorshipService.Assessment assessAuthorship(@PathVariable Long id) {
        return authorship.assess(id);
    }

    @GetMapping("/articles/{id}/folder-suggestions")
    public List<RelatedService.FolderSuggestion> folderSuggestions(@PathVariable Long id) {
        return related.folderSuggestions(id);
    }

    @PostMapping("/digest")
    public DigestService.Digest digest(@RequestBody Requests.Digest request) {
        return digests.create(request.feedId(), request.feedFolderId(), request.since());
    }

    /** Sendet Ereignisse, bis der Browser die Verbindung schließt; danach läuft der Aufruf still zu Ende. */
    private static final class StreamSender {
        private final SseEmitter emitter;
        private volatile boolean open = true;

        StreamSender(SseEmitter emitter) {
            this.emitter = emitter;
            emitter.onTimeout(() -> open = false);
            emitter.onError(e -> open = false);
            emitter.onCompletion(() -> open = false);
        }

        void send(String event, Object data) {
            if (!open) {
                return;
            }
            try {
                emitter.send(SseEmitter.event().name(event).data(data, MediaType.APPLICATION_JSON));
            } catch (IOException | IllegalStateException e) {
                open = false;
            }
        }

        void complete() {
            if (open) {
                emitter.complete();
            }
        }
    }
}
