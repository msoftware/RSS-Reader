package de.example.reader.ai;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Schlanker Client für OpenAI-kompatible Endpunkte (Abschnitt 9): nur {@code POST /chat/completions},
 * {@code POST /embeddings} und {@code GET /models}. Basis-URL und Schlüssel kommen bei jedem Aufruf aus den
 * Einstellungen, weil der Nutzer sie zur Laufzeit ändert. 429 und 5xx werden bis zu zweimal wiederholt,
 * mit wachsendem Abstand und unter Beachtung von {@code Retry-After}.
 *
 * <p>Reasoning-Modelle denken vor der Antwort nach, und diese Tokens zählen zu {@code max_tokens}. Ist das
 * Budget damit aufgebraucht, kommt {@code finish_reason: "length"} ohne Text. Dann wird einmal mit
 * {@link #REASONING_RESERVE} zusätzlichen Tokens wiederholt; das Modell wird gemerkt und bekommt die Reserve
 * künftig gleich mit (bezahlt wird nur, was es tatsächlich verbraucht).
 *
 * <p>Bei OpenRouter schaltet der Client das Nachdenken ab oder auf die kleinste Stufe ({@code reasoning}),
 * soweit die Modellliste das für das Modell erlaubt: Für Zusammenfassen und Übersetzen bringt es wenig, und
 * manche Modelle denken sonst, bis das Budget aufgebraucht ist.
 *
 * <p>Der Timeout aus den Einstellungen begrenzt ohne Streaming die ganze Antwort. Beim Streaming begrenzt er
 * nur die Wartezeit bis zum Beginn der Antwort und zwischen zwei Zeilen: Lange Übersetzungen dürfen dauern,
 * solange der Anbieter liefert.
 */
@Component
public class OpenAiCompatibleClient {

    public record Message(String role, String content) {
        public static Message system(String content) {
            return new Message("system", content);
        }

        public static Message user(String content) {
            return new Message("user", content);
        }
    }

    /** @param json Antwort als JSON-Objekt anfordern ({@code response_format}) */
    public record ChatOptions(int maxTokens, double temperature, boolean json) {
    }

    public record ChatResult(String content, Integer tokensIn, Integer tokensOut) {
    }

    public record EmbeddingResult(List<float[]> vectors, Integer tokensIn) {
    }

    private static final Logger log = LoggerFactory.getLogger(OpenAiCompatibleClient.class);
    static final int MAX_RETRIES = 2;
    /** Zusätzliche Tokens für das Nachdenken von Reasoning-Modellen. */
    static final int REASONING_RESERVE = 8_000;
    private static final int MAX_ERROR_LENGTH = 300;

    private final JsonMapper json;
    private final HttpClient httpClient;
    private final Duration retryBase;
    private final Duration maxRetryWait;
    /** Endpunkt und Modell ({@code basis|modell}), die nachweislich vor der Antwort nachdenken. */
    private final Set<String> reasoningModels = ConcurrentHashMap.newKeySet();
    /** Reasoning-Angaben der Modelle je Basis-URL, aus {@code GET /models} (nur OpenRouter). */
    private final Map<String, ReasoningCatalog> reasoningCatalogs = new ConcurrentHashMap<>();
    static final Duration CATALOG_TTL = Duration.ofHours(24);
    private static final Duration CATALOG_RETRY = Duration.ofMinutes(10);
    private static final List<String> EFFORTS = List.of("none", "minimal", "low", "medium", "high", "xhigh", "max");

    private record ReasoningCatalog(Map<String, JsonNode> models, java.time.Instant expires) {
    }

    /** Schließt Streams, bei denen zu lange nichts ankommt. */
    private static final ScheduledExecutorService WATCHDOG = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "ai-stream-watchdog");
        t.setDaemon(true);
        return t;
    });

    public OpenAiCompatibleClient(JsonMapper json,
                                  @Value("${reader.ai.retry-base:1s}") Duration retryBase,
                                  @Value("${reader.ai.max-retry-wait:30s}") Duration maxRetryWait) {
        this.json = json;
        this.retryBase = retryBase;
        this.maxRetryWait = maxRetryWait;
        // Keine Weiterleitungen: der Schlüssel soll nur an die eingetragene Adresse gehen
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    /** IDs der Modelle aus {@code GET /models}. */
    public List<String> models(AiEndpoint endpoint) {
        JsonNode root = withRetry(() -> exchange(endpoint, "GET", "/models", null, this::readJson));
        List<String> ids = new ArrayList<>();
        JsonNode data = root.path("data");
        if (!data.isArray()) {
            throw invalid("Die Modellliste hat ein unbekanntes Format.");
        }
        data.forEach(m -> {
            if (m.path("id").isString()) {
                ids.add(m.path("id").asString());
            }
        });
        ids.sort(String.CASE_INSENSITIVE_ORDER);
        return ids;
    }

    public ChatResult chat(AiEndpoint endpoint, String model, List<Message> messages, ChatOptions options) {
        String key = reasoningKey(endpoint, model);
        boolean reserve = reasoningModels.contains(key);
        Integer wastedTokens = null;
        while (true) {
            int maxTokens = budget(options, reserve);
            String body = chatBody(model, messages, options, maxTokens, reasoning(endpoint, model), false);
            JsonNode root = withRetry(() -> exchange(endpoint, "POST", "/chat/completions", body, this::readJson));
            JsonNode choice = root.path("choices").path(0);
            JsonNode message = choice.path("message");
            JsonNode usage = root.path("usage");
            String text = text(message.path("content"));
            String finish = choice.path("finish_reason").isString() ? choice.path("finish_reason").asString() : null;
            if (thinks(message.path("reasoning"), usage)) {
                remember(key, model);
            }
            if (text.isBlank()) {
                if ("length".equals(finish) && !reserve) {
                    remember(key, model);
                    reserve = true;
                    wastedTokens = intOrNull(usage, "completion_tokens");
                    continue;
                }
                throw noText(finish, maxTokens);
            }
            return new ChatResult(text, intOrNull(usage, "prompt_tokens"),
                    sum(intOrNull(usage, "completion_tokens"), wastedTokens));
        }
    }

    /**
     * Chat mit Streaming (Server-Sent Events). {@code onDelta} bekommt jedes Textstück; wiederholt wird
     * nur, solange noch nichts angekommen ist.
     */
    public ChatResult chatStream(AiEndpoint endpoint, String model, List<Message> messages, ChatOptions options,
                                 Consumer<String> onDelta) {
        String key = reasoningKey(endpoint, model);
        boolean reserve = reasoningModels.contains(key);
        while (true) {
            int maxTokens = budget(options, reserve);
            String body = chatBody(model, messages, options, maxTokens, reasoning(endpoint, model), true);
            StreamResult result = withRetry(() -> stream(endpoint, body, onDelta));
            if (result.thinks()) {
                remember(key, model);
            }
            if (result.text().isBlank()) {
                // Ohne Text ist noch nichts angezeigt worden, eine Wiederholung ist also unsichtbar.
                if ("length".equals(result.finish()) && !reserve) {
                    remember(key, model);
                    reserve = true;
                    continue;
                }
                throw noText(result.finish(), maxTokens);
            }
            return new ChatResult(result.text(), result.tokensIn(), result.tokensOut());
        }
    }

    private record StreamResult(String text, String finish, boolean thinks, Integer tokensIn, Integer tokensOut) {
    }

    /** Gestreamte Anfrage direkt über den JDK-Client, mit Leerlauf-Timeout statt Gesamt-Timeout. */
    private StreamResult stream(AiEndpoint endpoint, String body, Consumer<String> onDelta) {
        Duration idle = Duration.ofSeconds(endpoint.timeoutSeconds());
        HttpRequest.Builder request;
        try {
            request = HttpRequest.newBuilder(URI.create(endpoint.baseUrl() + "/chat/completions"));
        } catch (IllegalArgumentException e) {
            throw new AiException(AiException.Reason.OTHER, "Ungültige Basis-URL.");
        }
        HttpHeaders h = new HttpHeaders();
        headers(h, endpoint);
        h.setContentType(MediaType.APPLICATION_JSON);
        h.forEach((name, values) -> values.forEach(value -> request.header(name, value)));
        request.timeout(idle) // gilt bis zum Beginn der Antwort
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
        HttpResponse<InputStream> response;
        try {
            response = httpClient.send(request.build(), HttpResponse.BodyHandlers.ofInputStream());
        } catch (HttpTimeoutException e) {
            throw timeout(endpoint);
        } catch (IOException e) {
            throw new AiException(AiException.Reason.NETWORK, "Der Anbieter ist nicht erreichbar: "
                    + e.getClass().getSimpleName());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AiException(AiException.Reason.NETWORK, "Die Anfrage an den Anbieter wurde abgebrochen.");
        }
        IdleGuard guard = new IdleGuard(response.body(), idle);
        try (InputStream in = response.body()) {
            int status = response.statusCode();
            if (status < 200 || status >= 300) {
                throw httpError(status, in.readNBytes(16 * 1024),
                        response.headers().firstValue(HttpHeaders.RETRY_AFTER).orElse(null), endpoint);
            }
            return readStream(in, guard, onDelta);
        } catch (IOException e) {
            if (guard.fired()) {
                throw new AiException(AiException.Reason.TIMEOUT, "Der Anbieter hat " + endpoint.timeoutSeconds()
                        + " s lang nichts mehr gesendet.");
            }
            throw new AiException(AiException.Reason.NETWORK, "Die Verbindung zum Anbieter ist abgebrochen: "
                    + e.getClass().getSimpleName());
        } finally {
            guard.stop();
        }
    }

    /** Schließt den Stream, wenn {@code idle} lang keine Zeile ankommt; jede Zeile setzt die Frist neu. */
    private static final class IdleGuard {
        private final InputStream in;
        private final Duration idle;
        private final AtomicBoolean fired = new AtomicBoolean();
        private ScheduledFuture<?> pending;

        IdleGuard(InputStream in, Duration idle) {
            this.in = in;
            this.idle = idle;
            touch();
        }

        synchronized void touch() {
            if (pending != null) {
                pending.cancel(false);
            }
            pending = WATCHDOG.schedule(() -> {
                fired.set(true);
                try {
                    in.close();
                } catch (IOException ignored) {
                    // Der Leser bekommt ohnehin eine IOException
                }
            }, idle.toMillis(), TimeUnit.MILLISECONDS);
        }

        synchronized void stop() {
            if (pending != null) {
                pending.cancel(false);
            }
        }

        boolean fired() {
            return fired.get();
        }
    }

    private StreamResult readStream(InputStream in, IdleGuard guard, Consumer<String> onDelta) throws IOException {
        StringBuilder text = new StringBuilder();
        String finish = null;
        boolean thinks = false;
        Integer tokensIn = null;
        Integer tokensOut = null;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                guard.touch(); // auch Kommentare wie ": OPENROUTER PROCESSING" halten die Verbindung
                if (!line.startsWith("data:")) {
                    continue; // Kommentare und Leerzeilen
                }
                String data = line.substring(5).strip();
                if (data.equals("[DONE]")) {
                    break;
                }
                JsonNode chunk = parse(data);
                if (chunk.has("error")) {
                    throw new AiException(AiException.Reason.OTHER, "Der Anbieter meldet: " + errorText(chunk));
                }
                JsonNode choice = chunk.path("choices").path(0);
                String delta = text(choice.path("delta").path("content"));
                if (!delta.isEmpty()) {
                    text.append(delta);
                    onDelta.accept(delta);
                }
                if (thinks(choice.path("delta").path("reasoning"), chunk.path("usage"))) {
                    thinks = true;
                }
                if (choice.path("finish_reason").isString()) {
                    finish = choice.path("finish_reason").asString();
                }
                if (chunk.path("usage").isObject()) {
                    tokensIn = intOrNull(chunk.path("usage"), "prompt_tokens");
                    tokensOut = intOrNull(chunk.path("usage"), "completion_tokens");
                }
            }
        }
        return new StreamResult(text.toString(), finish, thinks, tokensIn, tokensOut);
    }

    /**
     * Text einer Antwort: meist eine Zeichenkette, bei manchen Anbietern eine Liste von Teilen
     * ({@code [{"type":"text","text":"…"}]}).
     */
    private static String text(JsonNode content) {
        if (content.isString()) {
            return content.asString();
        }
        StringBuilder text = new StringBuilder();
        if (content.isArray()) {
            content.forEach(part -> {
                if (part.path("text").isString() && !"reasoning".equals(part.path("type").asString(""))) {
                    text.append(part.path("text").asString());
                }
            });
        }
        return text.toString();
    }

    /** Hat das Modell nachgedacht? Reasoning-Text oder gezählte Reasoning-Tokens zeigen es an. */
    private static boolean thinks(JsonNode reasoning, JsonNode usage) {
        Integer tokens = intOrNull(usage.path("completion_tokens_details"), "reasoning_tokens");
        return reasoning.isString() && !reasoning.asString().isBlank() || tokens != null && tokens > 0;
    }

    private static int budget(ChatOptions options, boolean reserve) {
        return reserve ? options.maxTokens() + REASONING_RESERVE : options.maxTokens();
    }

    private static String reasoningKey(AiEndpoint endpoint, String model) {
        return endpoint.baseUrl() + "|" + model;
    }

    private void remember(String key, String model) {
        if (reasoningModels.add(key)) {
            log.info("Modell {} denkt vor der Antwort nach; Anfragen bekommen {} Tokens Reserve.", model,
                    REASONING_RESERVE);
        }
    }

    private static AiException noText(String finish, int maxTokens) {
        if ("length".equals(finish)) {
            return new AiException(AiException.Reason.OTHER, "Das Chat-Modell hat sein Limit von " + maxTokens
                    + " Tokens aufgebraucht, ohne Text zu liefern – vermutlich mit Nachdenken (Reasoning). "
                    + "Wähle ein Modell ohne Reasoning.");
        }
        if ("content_filter".equals(finish)) {
            return new AiException(AiException.Reason.OTHER,
                    "Der Anbieter hat die Antwort des Chat-Modells gefiltert (content_filter).");
        }
        return new AiException(AiException.Reason.OTHER, "Die Antwort des Chat-Modells enthält keinen Text"
                + (finish == null ? "." : " (finish_reason: " + finish + ")."));
    }

    private static Integer sum(Integer a, Integer b) {
        if (a == null) {
            return b;
        }
        return b == null ? a : Integer.valueOf(a + b);
    }

    /** Vektoren in der Reihenfolge der Eingaben. {@code dimensions} wird mitgeschickt, wenn größer 0. */
    public EmbeddingResult embed(AiEndpoint endpoint, String model, int dimensions, List<String> inputs) {
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("model", model);
        request.put("input", inputs);
        if (dimensions > 0) {
            request.put("dimensions", dimensions);
        }
        String body = write(request);
        JsonNode root = withRetry(() -> exchange(endpoint, "POST", "/embeddings", body, this::readJson));
        JsonNode data = root.path("data");
        if (!data.isArray() || data.size() != inputs.size()) {
            throw invalid("Die Embedding-Antwort enthält nicht für jede Eingabe einen Vektor.");
        }
        float[][] vectors = new float[inputs.size()][];
        for (int i = 0; i < data.size(); i++) {
            JsonNode item = data.get(i);
            int index = item.path("index").isNumber() ? item.path("index").asInt() : i;
            JsonNode values = item.path("embedding");
            if (index < 0 || index >= vectors.length || !values.isArray() || values.isEmpty()) {
                throw invalid("Die Embedding-Antwort hat ein unbekanntes Format.");
            }
            float[] vector = new float[values.size()];
            for (int j = 0; j < vector.length; j++) {
                vector[j] = (float) values.get(j).asDouble();
            }
            vectors[index] = vector;
        }
        for (float[] vector : vectors) {
            if (vector == null) {
                throw invalid("Die Embedding-Antwort enthält nicht für jede Eingabe einen Vektor.");
            }
        }
        return new EmbeddingResult(List.of(vectors), intOrNull(root.path("usage"), "prompt_tokens"));
    }

    /**
     * Parameter {@code reasoning} für OpenRouter: aus, wenn das Modell es erlaubt, sonst die kleinste Stufe.
     * {@code null}, wenn das Modell nicht nachdenkt oder der Anbieter keine Angaben macht.
     */
    Map<String, Object> reasoning(AiEndpoint endpoint, String model) {
        if (!providesReasoningInfo(endpoint)) {
            return null;
        }
        JsonNode info = catalog(endpoint).get(model);
        if (info == null || !info.isObject()) {
            return null;
        }
        List<String> efforts = new ArrayList<>();
        info.path("supported_efforts").forEach(e -> efforts.add(e.asString("")));
        boolean mandatory = info.path("mandatory").asBoolean(false);
        if (!mandatory && efforts.isEmpty()) {
            return Map.of("enabled", false);
        }
        return EFFORTS.stream()
                .filter(efforts::contains)
                .filter(e -> !mandatory || !e.equals("none"))
                .findFirst()
                .<Map<String, Object>>map(e -> Map.of("effort", e))
                .orElse(null);
    }

    /** Nur OpenRouter nennt in {@code GET /models}, ob und wie ein Modell nachdenkt. */
    boolean providesReasoningInfo(AiEndpoint endpoint) {
        try {
            String host = URI.create(endpoint.baseUrl()).getHost();
            return host != null && (host.equals("openrouter.ai") || host.endsWith(".openrouter.ai"));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private Map<String, JsonNode> catalog(AiEndpoint endpoint) {
        ReasoningCatalog cached = reasoningCatalogs.get(endpoint.baseUrl());
        java.time.Instant now = java.time.Instant.now();
        if (cached != null && now.isBefore(cached.expires())) {
            return cached.models();
        }
        Map<String, JsonNode> models = new java.util.HashMap<>();
        Duration ttl = CATALOG_TTL;
        try {
            JsonNode root = exchange(endpoint, "GET", "/models", null, this::readJson);
            root.path("data").forEach(m -> {
                if (m.path("id").isString() && m.path("reasoning").isObject()) {
                    models.put(m.path("id").asString(), m.path("reasoning"));
                }
            });
        } catch (AiException e) {
            log.debug("Modellliste für Reasoning-Angaben nicht abrufbar: {}", e.getMessage());
            ttl = CATALOG_RETRY; // ohne Angaben geht es mit der Reserve weiter
        }
        reasoningCatalogs.put(endpoint.baseUrl(), new ReasoningCatalog(Map.copyOf(models), now.plus(ttl)));
        return models;
    }

    private String chatBody(String model, List<Message> messages, ChatOptions options, int maxTokens,
                            Map<String, Object> reasoning, boolean stream) {
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("model", model);
        request.put("messages", messages.stream().map(m -> Map.of("role", m.role(), "content", m.content())).toList());
        request.put("max_tokens", maxTokens);
        request.put("temperature", options.temperature());
        if (reasoning != null) {
            request.put("reasoning", reasoning);
        }
        if (options.json()) {
            request.put("response_format", Map.of("type", "json_object"));
        }
        if (stream) {
            request.put("stream", true);
            request.put("stream_options", Map.of("include_usage", true));
        }
        return write(request);
    }

    @FunctionalInterface
    private interface ResponseReader<T> {
        T read(ClientHttpResponse response) throws IOException;
    }

    private <T> T exchange(AiEndpoint endpoint, String method, String path, String body, ResponseReader<T> reader) {
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofSeconds(endpoint.timeoutSeconds()));
        RestClient client = RestClient.builder().requestFactory(factory).build();
        String uri = endpoint.baseUrl() + path;
        long start = System.nanoTime();
        try {
            RestClient.RequestBodySpec spec = client.method(org.springframework.http.HttpMethod.valueOf(method))
                    .uri(uri)
                    .headers(h -> headers(h, endpoint));
            if (body != null) {
                spec.contentType(MediaType.APPLICATION_JSON).body(body);
            }
            return spec.exchange((request, response) -> {
                int status = response.getStatusCode().value();
                if (status >= 200 && status < 300) {
                    return reader.read(response);
                }
                throw httpError(status, response, endpoint);
            }, true);
        } catch (ResourceAccessException e) {
            Throwable cause = e.getCause();
            boolean late = System.nanoTime() - start >= TimeUnit.SECONDS.toNanos(endpoint.timeoutSeconds());
            // Nach Ablauf schließt Spring den Antwort-Stream; das Lesen endet dann mit einer IOException
            if (cause instanceof HttpTimeoutException || cause instanceof java.net.SocketTimeoutException || late) {
                throw timeout(endpoint);
            }
            throw new AiException(AiException.Reason.NETWORK, "Der Anbieter ist nicht erreichbar: "
                    + (cause == null ? e.getClass().getSimpleName() : cause.getClass().getSimpleName()));
        } catch (IllegalArgumentException e) {
            throw new AiException(AiException.Reason.OTHER, "Ungültige Basis-URL.");
        }
    }

    private static AiException timeout(AiEndpoint endpoint) {
        return new AiException(AiException.Reason.TIMEOUT,
                "Der Anbieter hat nicht rechtzeitig geantwortet (Timeout " + endpoint.timeoutSeconds() + " s).");
    }

    private static void headers(HttpHeaders h, AiEndpoint endpoint) {
        h.setAccept(List.of(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM));
        if (endpoint.apiKey() != null && !endpoint.apiKey().isBlank()) {
            h.setBearerAuth(endpoint.apiKey());
        }
        if (endpoint.referer() != null) {
            h.set("HTTP-Referer", endpoint.referer());
        }
        if (endpoint.appTitle() != null) {
            h.set("X-OpenRouter-Title", endpoint.appTitle());
        }
    }

    private AiException httpError(int status, ClientHttpResponse response, AiEndpoint endpoint) throws IOException {
        return httpError(status, response.getBody().readNBytes(16 * 1024),
                response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER), endpoint);
    }

    private AiException httpError(int status, byte[] bytes, String retryAfter, AiEndpoint endpoint) {
        String detail = providerMessage(bytes, endpoint);
        String suffix = detail == null ? "" : ": " + detail;
        if (status == 401 || status == 403) {
            return new AiException(AiException.Reason.AUTH, "Der Anbieter lehnt den API-Schlüssel ab (HTTP "
                    + status + ")" + suffix);
        }
        if (status == 429 || status >= 500) {
            return new AiException(AiException.Reason.RETRYABLE, (status == 429
                    ? "Zu viele Anfragen beim Anbieter (HTTP 429)" : "Fehler beim Anbieter (HTTP " + status + ")") + suffix,
                    retryAfter(retryAfter));
        }
        return new AiException(AiException.Reason.OTHER, "Anfrage abgelehnt (HTTP " + status + ")" + suffix);
    }

    /** Fehlermeldung des Anbieters, gekürzt und ohne Schlüssel. */
    private String providerMessage(byte[] bytes, AiEndpoint endpoint) {
        String text;
        try {
            text = errorText(json.readTree(bytes));
        } catch (JacksonException e) {
            text = new String(bytes, StandardCharsets.UTF_8).strip();
        }
        if (text == null || text.isBlank()) {
            return null;
        }
        if (endpoint.apiKey() != null && !endpoint.apiKey().isBlank()) {
            text = text.replace(endpoint.apiKey(), "***");
        }
        text = text.replaceAll("\\s+", " ");
        return text.length() > MAX_ERROR_LENGTH ? text.substring(0, MAX_ERROR_LENGTH) + " …" : text;
    }

    private static String errorText(JsonNode root) {
        JsonNode error = root.path("error");
        if (error.isString()) {
            return error.asString();
        }
        if (error.path("message").isString()) {
            return error.path("message").asString();
        }
        return root.path("message").isString() ? root.path("message").asString() : null;
    }

    private Duration retryAfter(String header) {
        if (header == null) {
            return null;
        }
        try {
            return Duration.ofSeconds(Math.max(0, Long.parseLong(header.strip())));
        } catch (NumberFormatException e) {
            return null; // HTTP-Datum: wachsender Abstand reicht
        }
    }

    private <T> T withRetry(Supplier<T> call) {
        for (int attempt = 0; ; attempt++) {
            try {
                return call.get();
            } catch (AiException e) {
                if (e.getReason() != AiException.Reason.RETRYABLE || attempt >= MAX_RETRIES) {
                    throw e;
                }
                Duration wait = retryBase.multipliedBy(1L << attempt);
                if (e.getRetryAfter() != null && e.getRetryAfter().compareTo(wait) > 0) {
                    wait = e.getRetryAfter();
                }
                if (wait.compareTo(maxRetryWait) > 0) {
                    throw e; // so lange wartet niemand vor dem Bildschirm
                }
                log.debug("KI-Anfrage wird in {} ms wiederholt: {}", wait.toMillis(), e.getMessage());
                try {
                    Thread.sleep(wait);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw e;
                }
            }
        }
    }

    private JsonNode readJson(ClientHttpResponse response) throws IOException {
        return parse(new String(response.getBody().readAllBytes(), StandardCharsets.UTF_8));
    }

    private JsonNode parse(String text) {
        try {
            return json.readTree(text);
        } catch (JacksonException e) {
            throw invalid("Die Antwort des Anbieters ist kein gültiges JSON.");
        }
    }

    private String write(Object value) {
        return json.writeValueAsString(value);
    }

    private static Integer intOrNull(JsonNode node, String field) {
        return node.path(field).isNumber() ? node.path(field).asInt() : null;
    }

    private static AiException invalid(String message) {
        return new AiException(AiException.Reason.INVALID_RESPONSE, message);
    }
}
