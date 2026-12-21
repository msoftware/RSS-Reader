package de.example.reader.web;

import de.example.reader.ai.AiException;
import de.example.reader.ai.AiFeatures;
import de.example.reader.ai.AiGateway;
import de.example.reader.ai.AiSettings;
import de.example.reader.ai.AiSettingsService;
import de.example.reader.ai.AiSettingsUpdate;
import de.example.reader.ai.DigestService;
import de.example.reader.ai.EmbeddingService;
import de.example.reader.ai.Prompts;
import de.example.reader.ai.RelatedService;
import de.example.reader.ai.SummaryService;
import de.example.reader.ai.VectorIndex;
import de.example.reader.domain.AiUsage;
import de.example.reader.service.ApiException;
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

import java.io.IOException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** KI-Erweiterungen (Abschnitt 9). */
@RestController
@RequestMapping("/api/ai")
public class AiController {

    public record SummaryDto(String summary, String model, Instant createdAt, boolean cached) {
        static SummaryDto of(SummaryService.Summary s) {
            return new SummaryDto(s.text(), s.model(), s.createdAt(), s.cached());
        }
    }

    private static final Logger log = LoggerFactory.getLogger(AiController.class);

    private final AiSettingsService settings;
    private final AiGateway gateway;
    private final EmbeddingService embeddings;
    private final SummaryService summaries;
    private final RelatedService related;
    private final DigestService digests;
    private final VectorIndex index;
    private final Prompts prompts;
    private final ExecutorService streams = Executors.newVirtualThreadPerTaskExecutor();

    public AiController(AiSettingsService settings, AiGateway gateway, EmbeddingService embeddings,
                        SummaryService summaries, RelatedService related, DigestService digests, VectorIndex index,
                        Prompts prompts) {
        this.settings = settings;
        this.gateway = gateway;
        this.embeddings = embeddings;
        this.summaries = summaries;
        this.related = related;
        this.digests = digests;
        this.index = index;
        this.prompts = prompts;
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
        EmbeddingService.Progress progress = embeddings.progress(s);
        AiUsage usage = gateway.usageToday();
        return new AiStatusDto(s.enabled(), features,
                s.embeddingModel() != null && s.embeddingDimensions() != index.dimension(),
                new AiStatusDto.Embeddings(progress.done(), progress.total(), progress.running(), progress.error()),
                new AiStatusDto.Usage(usage.getChatRequests(), s.dailyChatLimit(), usage.getEmbeddingRequests(),
                        usage.getTokensIn(), usage.getTokensOut()));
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
        long timeout = (settings.get().chatTimeoutSeconds() + 60) * 1000L;
        SseEmitter emitter = new SseEmitter(timeout);
        StreamSender sender = new StreamSender(emitter);
        streams.execute(() -> {
            try {
                SummaryService.Summary summary = summaries.summarize(id, delta -> sender.send("delta", Map.of("text", delta)));
                sender.send("done", SummaryDto.of(summary));
            } catch (AiException | ApiException e) {
                sender.send("failure", Map.of("message", e.getMessage()));
            } catch (RuntimeException e) {
                log.error("Zusammenfassung fehlgeschlagen", e);
                sender.send("failure", Map.of("message", "Interner Fehler. Bitte später erneut versuchen."));
            } finally {
                sender.complete();
            }
        });
        return emitter;
    }

    @GetMapping("/articles/{id}/similar")
    public List<RelatedService.SimilarArticle> similar(@PathVariable Long id) {
        return related.similar(id);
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
