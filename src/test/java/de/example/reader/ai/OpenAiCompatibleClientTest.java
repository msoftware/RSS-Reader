package de.example.reader.ai;

import de.example.reader.ai.OpenAiCompatibleClient.ChatOptions;
import de.example.reader.ai.OpenAiCompatibleClient.ChatResult;
import de.example.reader.ai.OpenAiCompatibleClient.Message;
import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Der Client gegen einen simulierten OpenAI-kompatiblen Endpunkt (Abschnitt 9, Tests). */
class OpenAiCompatibleClientTest {

    private static final String KEY = "sk-test-geheim-1234567890";
    private final JsonMapper json = JsonMapper.builder().build();
    private MockWebServer server;
    private OpenAiCompatibleClient client;

    @BeforeEach
    void start() throws Exception {
        server = new MockWebServer();
        server.start();
        client = new OpenAiCompatibleClient(json, Duration.ofMillis(10), Duration.ofSeconds(5));
    }

    @AfterEach
    void stop() {
        server.close();
    }

    private AiEndpoint endpoint(int timeoutSeconds) {
        String base = server.url("/api/v1").toString();
        return new AiEndpoint(base, KEY, "https://reader.example", "RSS Reader", timeoutSeconds);
    }

    private static MockResponse json(int code, String body) {
        return new MockResponse.Builder().code(code).addHeader("Content-Type", "application/json").body(body).build();
    }

    @Test
    void listsModelsWithBearerAndAttributionHeaders() throws Exception {
        server.enqueue(json(200, "{\"data\":[{\"id\":\"b/zwei\"},{\"id\":\"a/eins\"}]}"));
        assertThat(client.models(endpoint(5))).containsExactly("a/eins", "b/zwei");
        RecordedRequest request = server.takeRequest();
        assertThat(request.getUrl().encodedPath()).isEqualTo("/api/v1/models");
        assertThat(request.getHeaders().get("Authorization")).isEqualTo("Bearer " + KEY);
        assertThat(request.getHeaders().get("HTTP-Referer")).isEqualTo("https://reader.example");
        assertThat(request.getHeaders().get("X-OpenRouter-Title")).isEqualTo("RSS Reader");
    }

    @Test
    void sendsNoAuthorizationWithoutKey() throws Exception {
        server.enqueue(json(200, "{\"data\":[]}"));
        client.models(new AiEndpoint(server.url("/v1").toString(), null, null, null, 5));
        assertThat(server.takeRequest().getHeaders().get("Authorization")).isNull();
    }

    @Test
    void chatReturnsTextAndUsage() throws Exception {
        server.enqueue(json(200, """
                {"choices":[{"message":{"role":"assistant","content":"- Punkt eins"}}],
                 "usage":{"prompt_tokens":120,"completion_tokens":8}}"""));
        ChatResult result = client.chat(endpoint(5), "anbieter/modell",
                List.of(Message.system("System"), Message.user("Frage")), new ChatOptions(100, 0.2, true));
        assertThat(result.content()).isEqualTo("- Punkt eins");
        assertThat(result.tokensIn()).isEqualTo(120);
        assertThat(result.tokensOut()).isEqualTo(8);
        JsonNode body = json.readTree(server.takeRequest().getBody().utf8());
        assertThat(body.path("model").asString()).isEqualTo("anbieter/modell");
        assertThat(body.path("messages").get(0).path("role").asString()).isEqualTo("system");
        assertThat(body.path("max_tokens").asInt()).isEqualTo(100);
        assertThat(body.path("response_format").path("type").asString()).isEqualTo("json_object");
    }

    @Test
    void streamsDeltasFromServerSentEvents() throws Exception {
        String sse = """
                : OPENROUTER PROCESSING

                data: {"choices":[{"delta":{"role":"assistant","content":""}}]}

                data: {"choices":[{"delta":{"content":"- Erster"}}]}

                data: {"choices":[{"delta":{"content":" Punkt"}}]}

                data: {"choices":[],"usage":{"prompt_tokens":50,"completion_tokens":4}}

                data: [DONE]

                """;
        server.enqueue(new MockResponse.Builder().code(200).addHeader("Content-Type", "text/event-stream").body(sse).build());
        List<String> deltas = new ArrayList<>();
        ChatResult result = client.chatStream(endpoint(5), "m", List.of(Message.user("x")),
                new ChatOptions(100, 0.2, false), deltas::add);
        assertThat(deltas).containsExactly("- Erster", " Punkt");
        assertThat(result.content()).isEqualTo("- Erster Punkt");
        assertThat(result.tokensIn()).isEqualTo(50);
        JsonNode body = json.readTree(server.takeRequest().getBody().utf8());
        assertThat(body.path("stream").asBoolean()).isTrue();
    }

    @Test
    void embeddingsKeepInputOrderAndSendDimensions() throws Exception {
        server.enqueue(json(200, """
                {"data":[{"index":1,"embedding":[0.0,1.0]},{"index":0,"embedding":[1.0,0.0]}],
                 "usage":{"prompt_tokens":6}}"""));
        var result = client.embed(endpoint(5), "embed/modell", 2, List.of("eins", "zwei"));
        assertThat(result.vectors().get(0)).containsExactly(1f, 0f);
        assertThat(result.vectors().get(1)).containsExactly(0f, 1f);
        JsonNode body = json.readTree(server.takeRequest().getBody().utf8());
        assertThat(body.path("dimensions").asInt()).isEqualTo(2);
        assertThat(body.path("input").size()).isEqualTo(2);
    }

    @Test
    void rejectsEmbeddingResponseWithMissingVectors() {
        server.enqueue(json(200, "{\"data\":[{\"index\":0,\"embedding\":[1.0]}]}"));
        assertThatThrownBy(() -> client.embed(endpoint(5), "m", 0, List.of("eins", "zwei")))
                .isInstanceOf(AiException.class)
                .hasMessageContaining("nicht für jede Eingabe")
                .extracting(e -> ((AiException) e).getReason()).isEqualTo(AiException.Reason.INVALID_RESPONSE);
    }

    @Test
    void unauthorizedGivesReadableMessageWithoutKey() {
        server.enqueue(json(401, "{\"error\":{\"message\":\"Invalid key " + KEY + "\",\"code\":401}}"));
        assertThatThrownBy(() -> client.models(endpoint(5)))
                .isInstanceOf(AiException.class)
                .hasMessageContaining("lehnt den API-Schlüssel ab (HTTP 401)")
                .hasMessageNotContaining(KEY)
                .extracting(e -> ((AiException) e).getReason()).isEqualTo(AiException.Reason.AUTH);
        assertThat(server.getRequestCount()).isEqualTo(1);
    }

    @Test
    void retriesTooManyRequestsHonoringRetryAfter() throws Exception {
        server.enqueue(new MockResponse.Builder().code(429).addHeader("Retry-After", "1").body("{}").build());
        server.enqueue(json(503, "{\"error\":\"überlastet\"}"));
        server.enqueue(json(200, "{\"data\":[{\"id\":\"m\"}]}"));
        long start = System.nanoTime();
        assertThat(client.models(endpoint(5))).containsExactly("m");
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isGreaterThanOrEqualTo(Duration.ofSeconds(1));
        assertThat(server.getRequestCount()).isEqualTo(3);
    }

    @Test
    void givesUpAfterTwoRetries() {
        for (int i = 0; i < 3; i++) {
            server.enqueue(json(500, "{\"error\":{\"message\":\"kaputt\"}}"));
        }
        assertThatThrownBy(() -> client.models(endpoint(5)))
                .isInstanceOf(AiException.class)
                .hasMessageContaining("HTTP 500").hasMessageContaining("kaputt");
        assertThat(server.getRequestCount()).isEqualTo(3);
    }

    @Test
    void reportsTimeout() {
        server.enqueue(json(200, "{\"data\":[]}").newBuilder().headersDelay(3, TimeUnit.SECONDS).build());
        assertThatThrownBy(() -> client.models(endpoint(1)))
                .isInstanceOf(AiException.class)
                .hasMessageContaining("nicht rechtzeitig")
                .extracting(e -> ((AiException) e).getReason()).isEqualTo(AiException.Reason.TIMEOUT);
    }

    @Test
    void reportsInvalidJson() {
        server.enqueue(json(200, "<html>Wartung</html>"));
        assertThatThrownBy(() -> client.chat(endpoint(5), "m", List.of(Message.user("x")), new ChatOptions(10, 0, false)))
                .isInstanceOf(AiException.class)
                .hasMessageContaining("kein gültiges JSON");
    }

    @Test
    void reportsUnreachableServer() {
        AiEndpoint closed = new AiEndpoint("http://localhost:1/v1", KEY, null, null, 2);
        assertThatThrownBy(() -> client.models(closed))
                .isInstanceOf(AiException.class)
                .extracting(e -> ((AiException) e).getReason()).isEqualTo(AiException.Reason.NETWORK);
    }
}
