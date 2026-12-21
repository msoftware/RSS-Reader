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
import java.io.InputStreamReader;
import java.net.http.HttpClient;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Schlanker Client für OpenAI-kompatible Endpunkte (Abschnitt 9): nur {@code POST /chat/completions},
 * {@code POST /embeddings} und {@code GET /models}. Basis-URL und Schlüssel kommen bei jedem Aufruf aus den
 * Einstellungen, weil der Nutzer sie zur Laufzeit ändert. 429 und 5xx werden bis zu zweimal wiederholt,
 * mit wachsendem Abstand und unter Beachtung von {@code Retry-After}.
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
    private static final int MAX_ERROR_LENGTH = 300;

    private final JsonMapper json;
    private final HttpClient httpClient;
    private final Duration retryBase;
    private final Duration maxRetryWait;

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
        String body = chatBody(model, messages, options, false);
        JsonNode root = withRetry(() -> exchange(endpoint, "POST", "/chat/completions", body, this::readJson));
        JsonNode content = root.path("choices").path(0).path("message").path("content");
        if (!content.isString()) {
            throw invalid("Die Antwort des Chat-Modells enthält keinen Text.");
        }
        JsonNode usage = root.path("usage");
        return new ChatResult(content.asString(), intOrNull(usage, "prompt_tokens"), intOrNull(usage, "completion_tokens"));
    }

    /**
     * Chat mit Streaming (Server-Sent Events). {@code onDelta} bekommt jedes Textstück; wiederholt wird
     * nur, solange noch nichts angekommen ist.
     */
    public ChatResult chatStream(AiEndpoint endpoint, String model, List<Message> messages, ChatOptions options,
                                 Consumer<String> onDelta) {
        String body = chatBody(model, messages, options, true);
        return withRetry(() -> exchange(endpoint, "POST", "/chat/completions", body, response -> {
            StringBuilder text = new StringBuilder();
            Integer[] usage = new Integer[2];
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(response.getBody(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (!line.startsWith("data:")) {
                        continue; // Kommentare wie ": OPENROUTER PROCESSING" und Leerzeilen
                    }
                    String data = line.substring(5).strip();
                    if (data.equals("[DONE]")) {
                        break;
                    }
                    JsonNode chunk = parse(data);
                    if (chunk.has("error")) {
                        throw new AiException(AiException.Reason.OTHER, "Der Anbieter meldet: " + errorText(chunk));
                    }
                    JsonNode delta = chunk.path("choices").path(0).path("delta").path("content");
                    if (delta.isString() && !delta.asString().isEmpty()) {
                        text.append(delta.asString());
                        onDelta.accept(delta.asString());
                    }
                    if (chunk.path("usage").isObject()) {
                        usage[0] = intOrNull(chunk.path("usage"), "prompt_tokens");
                        usage[1] = intOrNull(chunk.path("usage"), "completion_tokens");
                    }
                }
            }
            return new ChatResult(text.toString(), usage[0], usage[1]);
        }));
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

    private String chatBody(String model, List<Message> messages, ChatOptions options, boolean stream) {
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("model", model);
        request.put("messages", messages.stream().map(m -> Map.of("role", m.role(), "content", m.content())).toList());
        request.put("max_tokens", options.maxTokens());
        request.put("temperature", options.temperature());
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
            if (cause instanceof HttpTimeoutException || cause instanceof java.net.SocketTimeoutException) {
                throw new AiException(AiException.Reason.TIMEOUT,
                        "Der Anbieter hat nicht rechtzeitig geantwortet (Timeout " + endpoint.timeoutSeconds() + " s).");
            }
            throw new AiException(AiException.Reason.NETWORK, "Der Anbieter ist nicht erreichbar: "
                    + (cause == null ? e.getClass().getSimpleName() : cause.getClass().getSimpleName()));
        } catch (IllegalArgumentException e) {
            throw new AiException(AiException.Reason.OTHER, "Ungültige Basis-URL.");
        }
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
        byte[] bytes = response.getBody().readNBytes(16 * 1024);
        String detail = providerMessage(bytes, endpoint);
        String suffix = detail == null ? "" : ": " + detail;
        if (status == 401 || status == 403) {
            return new AiException(AiException.Reason.AUTH, "Der Anbieter lehnt den API-Schlüssel ab (HTTP "
                    + status + ")" + suffix);
        }
        if (status == 429 || status >= 500) {
            return new AiException(AiException.Reason.RETRYABLE, (status == 429
                    ? "Zu viele Anfragen beim Anbieter (HTTP 429)" : "Fehler beim Anbieter (HTTP " + status + ")") + suffix,
                    retryAfter(response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)));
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
