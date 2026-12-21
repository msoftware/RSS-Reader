package de.example.reader.ai;

import de.example.reader.ai.OpenAiCompatibleClient.ChatOptions;
import de.example.reader.ai.OpenAiCompatibleClient.ChatResult;
import de.example.reader.ai.OpenAiCompatibleClient.EmbeddingResult;
import de.example.reader.ai.OpenAiCompatibleClient.Message;
import de.example.reader.domain.AiUsage;
import de.example.reader.repository.AiUsageRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.function.Consumer;

/**
 * Einziger Weg zum KI-Anbieter: prüft Hauptschalter, Modell und Tageslimit, zählt den Verbrauch und
 * schaltet die KI nach 401/403 ab, bis der Nutzer die Einstellungen ändert (Abschnitt 9).
 */
@Service
public class AiGateway {

    /** Warum eine Funktion gerade nicht nutzbar ist; {@code null} = nutzbar. */
    public record Availability(String chatReason, String embeddingReason) {
    }

    /** Letzter Netzwerkfehler; die Knöpfe sind danach eine Weile ausgegraut. */
    private record Failure(String message, Instant at) {
    }

    private static final Logger log = LoggerFactory.getLogger(AiGateway.class);
    static final Duration FAILURE_WINDOW = Duration.ofMinutes(2);

    private final AiSettingsService settings;
    private final OpenAiCompatibleClient client;
    private final AiUsageRepository usage;
    private final TransactionTemplate tx;
    private final Clock clock;
    private volatile Failure lastFailure;

    public AiGateway(AiSettingsService settings, OpenAiCompatibleClient client, AiUsageRepository usage,
                     TransactionTemplate tx, Clock clock) {
        this.settings = settings;
        this.client = client;
        this.usage = usage;
        // Verbrauch und Anmeldefehler werden auch gespeichert, wenn der Aufrufer nur lesend arbeitet
        // (z. B. „Testen“ einer Regel mit KI-Bedingung)
        this.tx = new TransactionTemplate(tx.getTransactionManager());
        this.tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.clock = clock;
    }

    /** Neue Einstellungen: alte Netzwerkfehler gelten nicht mehr. */
    @EventListener
    public void onSettingsChanged(AiSettingsService.SettingsChanged event) {
        lastFailure = null;
    }

    public AiSettings settings() {
        return settings.get();
    }

    public Availability availability(AiSettings s) {
        String common = commonReason(s);
        String chat = common != null ? common
                : s.chatModel() == null ? "Kein Chat-Modell eingestellt."
                : usageToday().getChatRequests() >= s.dailyChatLimit()
                ? "Tageslimit von " + s.dailyChatLimit() + " Chat-Aufrufen erreicht. Wieder möglich ab Mitternacht."
                : null;
        String embedding = common != null ? common
                : s.embeddingModel() == null ? "Kein Embedding-Modell eingestellt."
                : !s.features().embeddings() ? "Embeddings sind ausgeschaltet."
                : null;
        return new Availability(chat, embedding);
    }

    private String commonReason(AiSettings s) {
        if (!s.enabled()) {
            return "Die KI-Funktionen sind ausgeschaltet.";
        }
        if (s.authError() != null) {
            return s.authError() + " Bitte die KI-Einstellungen prüfen.";
        }
        Failure failure = lastFailure;
        if (failure != null && failure.at().plus(FAILURE_WINDOW).isAfter(clock.instant())) {
            return failure.message();
        }
        return null;
    }

    /** Chat-Aufruf ohne Streaming; {@code cheap} nimmt das günstige Modell. */
    public ChatResult chat(List<Message> messages, ChatOptions options, boolean cheap) {
        AiSettings s = requireChat();
        String model = cheap ? s.effectiveCheapModel() : s.chatModel();
        return call(s, () -> client.chat(s.chatEndpoint(), model, messages, options), true);
    }

    public ChatResult chatStream(List<Message> messages, ChatOptions options, Consumer<String> onDelta) {
        AiSettings s = requireChat();
        return call(s, () -> client.chatStream(s.chatEndpoint(), s.chatModel(), messages, options, onDelta), true);
    }

    /** Vektoren für bis zu 32 Texte mit dem eingestellten Embedding-Modell. */
    public EmbeddingResult embed(AiSettings s, List<String> inputs) {
        if (availability(s).embeddingReason() != null) {
            throw new AiException(AiException.Reason.UNAVAILABLE, availability(s).embeddingReason());
        }
        return call(s, () -> client.embed(s.embeddingEndpoint(), s.embeddingModel(), s.embeddingDimensions(), inputs), false);
    }

    /** Ergebnis eines Teils des Verbindungstests. */
    public record TestPart(boolean ok, String message, Integer dimensions) {
    }

    public record TestResult(TestPart models, TestPart chat, TestPart embeddings) {
    }

    /**
     * Modellliste des Chat- oder Embedding-Endpunkts; funktioniert auch bei ausgeschalteter KI, damit die
     * Einrichtung möglich ist.
     */
    public List<String> models(boolean embeddingEndpoint) {
        AiSettings s = settings.get();
        return client.models(embeddingEndpoint ? s.embeddingEndpoint() : s.chatEndpoint());
    }

    /**
     * Verbindungstest: {@code GET /models}, ein kurzer Chat-Aufruf und eine Embedding-Anfrage, je mit
     * Ergebnis. Läuft auch bei ausgeschalteter KI und ohne Tageslimit; ein Erfolg hebt eine Sperre nach
     * 401/403 auf.
     */
    public TestResult testConnection(String testPrompt) {
        AiSettings s = settings.get();
        TestPart models;
        try {
            int count = client.models(s.chatEndpoint()).size();
            models = new TestPart(true, count + " Modelle verfügbar.", null);
        } catch (AiException e) {
            models = new TestPart(false, e.getMessage(), null);
        }
        TestPart chat;
        if (s.chatModel() == null) {
            chat = new TestPart(false, "Kein Chat-Modell eingestellt.", null);
        } else {
            try {
                ChatResult result = client.chat(s.chatEndpoint(), s.chatModel(), List.of(Message.user(testPrompt)),
                        new ChatOptions(10, 0, false));
                countQuietly(true, result.tokensIn(), result.tokensOut());
                String reply = result.content().strip();
                chat = new TestPart(true, "Antwort: " + (reply.length() > 40 ? reply.substring(0, 40) + " …" : reply), null);
            } catch (AiException e) {
                chat = new TestPart(false, e.getMessage(), null);
            }
        }
        TestPart embeddings;
        if (s.embeddingModel() == null) {
            embeddings = new TestPart(false, "Kein Embedding-Modell eingestellt.", null);
        } else {
            try {
                EmbeddingResult result = client.embed(s.embeddingEndpoint(), s.embeddingModel(), s.embeddingDimensions(),
                        List.of("Verbindungstest"));
                countQuietly(false, result.tokensIn(), null);
                int length = result.vectors().getFirst().length;
                embeddings = length == s.embeddingDimensions()
                        ? new TestPart(true, "Vektorlänge " + length + ".", length)
                        : new TestPart(false, "Das Modell liefert Vektoren der Länge " + length + " statt "
                        + s.embeddingDimensions() + ". Bitte die Embedding-Dimensionen auf " + length + " setzen.", length);
            } catch (AiException e) {
                embeddings = new TestPart(false, e.getMessage(), null);
            }
        }
        boolean allOk = models.ok() && (s.chatModel() == null || chat.ok())
                && (s.embeddingModel() == null || embeddings.ok());
        if (allOk) {
            lastFailure = null;
            if (s.authError() != null) {
                settings.clearAuthError();
            }
        }
        return new TestResult(models, chat, embeddings);
    }

    private void countQuietly(boolean chat, Integer tokensIn, Integer tokensOut) {
        count(chat, tokensIn == null ? 0 : tokensIn, tokensOut == null ? 0 : tokensOut);
    }

    /** Modell für Chat-Ergebnisse, das im Zwischenspeicher steht. */
    public String chatModel() {
        return requireChat().chatModel();
    }

    private AiSettings requireChat() {
        AiSettings s = settings.get();
        String reason = availability(s).chatReason();
        if (reason != null) {
            throw new AiException(AiException.Reason.UNAVAILABLE, reason);
        }
        return s;
    }

    private <T> T call(AiSettings s, java.util.function.Supplier<T> request, boolean chat) {
        try {
            T result = request.get();
            lastFailure = null;
            long in = 0;
            long out = 0;
            if (result instanceof ChatResult c) {
                in = c.tokensIn() == null ? 0 : c.tokensIn();
                out = c.tokensOut() == null ? 0 : c.tokensOut();
            } else if (result instanceof EmbeddingResult e) {
                in = e.tokensIn() == null ? 0 : e.tokensIn();
            }
            count(chat, in, out);
            return result;
        } catch (AiException e) {
            switch (e.getReason()) {
                case AUTH -> {
                    log.warn("KI-Anbieter lehnt den Schlüssel ab, KI-Funktionen sind aus: {}", e.getMessage());
                    tx.executeWithoutResult(status -> settings.markAuthError(e.getMessage()));
                }
                case NETWORK, TIMEOUT -> lastFailure = new Failure(e.getMessage(), clock.instant());
                default -> {
                    // Einzelner Fehler: die Funktionen bleiben nutzbar
                }
            }
            if (chat && e.getReason() != AiException.Reason.UNAVAILABLE) {
                count(true, 0, 0); // auch fehlgeschlagene Aufrufe zählen gegen das Tageslimit
            }
            throw e;
        }
    }

    private void count(boolean chat, long tokensIn, long tokensOut) {
        tx.executeWithoutResult(status -> usage.add(today(), chat ? 1 : 0, chat ? 0 : 1, tokensIn, tokensOut));
    }

    public AiUsage usageToday() {
        return usage.findById(today()).orElseGet(() -> new AiUsage(today()));
    }

    public LocalDate today() {
        return LocalDate.ofInstant(clock.instant(), ZoneId.systemDefault());
    }
}
