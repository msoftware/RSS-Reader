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

    // Reasoning-Modelle: Nachdenken verbraucht max_tokens, dann fehlt der Text (finish_reason "length").

    private int maxTokensOf(RecordedRequest request) {
        return json.readTree(request.getBody().utf8()).path("max_tokens").asInt();
    }

    @Test
    void reasoningModelThatRunsOutOfTokensIsRetriedOnceWithReserveAndRemembered() throws Exception {
        server.enqueue(json(200, """
                {"choices":[{"finish_reason":"length","message":{"role":"assistant","content":null,
                  "reasoning":"Der Nutzer möchte eine Zusammenfassung …"}}],
                 "usage":{"prompt_tokens":900,"completion_tokens":500}}"""));
        server.enqueue(json(200, """
                {"choices":[{"finish_reason":"stop","message":{"content":"- Kernpunkt",
                  "reasoning":"…"}}],
                 "usage":{"prompt_tokens":900,"completion_tokens":700}}"""));
        server.enqueue(json(200, """
                {"choices":[{"finish_reason":"stop","message":{"content":"- Noch einer"}}]}"""));
        ChatOptions options = new ChatOptions(500, 0.2, false);

        ChatResult first = client.chat(endpoint(5), "nvidia/denker", List.of(Message.user("x")), options);
        assertThat(first.content()).isEqualTo("- Kernpunkt");
        assertThat(first.tokensOut()).as("verbrauchte Tokens beider Versuche").isEqualTo(1200);
        assertThat(maxTokensOf(server.takeRequest())).isEqualTo(500);
        assertThat(maxTokensOf(server.takeRequest())).isEqualTo(500 + OpenAiCompatibleClient.REASONING_RESERVE);

        client.chat(endpoint(5), "nvidia/denker", List.of(Message.user("y")), options);
        assertThat(maxTokensOf(server.takeRequest())).as("gemerkt: gleich mit Reserve")
                .isEqualTo(500 + OpenAiCompatibleClient.REASONING_RESERVE);
    }

    @Test
    void modelThatShowsReasoningTokensGetsTheReserveNextTime() throws Exception {
        server.enqueue(json(200, """
                {"choices":[{"finish_reason":"stop","message":{"content":"Antwort"}}],
                 "usage":{"completion_tokens":300,"completion_tokens_details":{"reasoning_tokens":250}}}"""));
        server.enqueue(json(200, """
                {"choices":[{"finish_reason":"stop","message":{"content":"Antwort"}}]}"""));
        client.chat(endpoint(5), "m", List.of(Message.user("x")), new ChatOptions(400, 0.2, false));
        client.chat(endpoint(5), "m", List.of(Message.user("x")), new ChatOptions(400, 0.2, false));
        assertThat(maxTokensOf(server.takeRequest())).isEqualTo(400);
        assertThat(maxTokensOf(server.takeRequest())).isEqualTo(400 + OpenAiCompatibleClient.REASONING_RESERVE);
    }

    @Test
    void stillNoTextWithReserveExplainsTheTokenLimit() {
        String empty = """
                {"choices":[{"finish_reason":"length","message":{"content":""}}]}""";
        server.enqueue(json(200, empty));
        server.enqueue(json(200, empty));
        assertThatThrownBy(() -> client.chat(endpoint(5), "m", List.of(Message.user("x")), new ChatOptions(100, 0, false)))
                .isInstanceOf(AiException.class)
                .hasMessageContaining("Limit von " + (100 + OpenAiCompatibleClient.REASONING_RESERVE) + " Tokens")
                .hasMessageContaining("Reasoning");
        assertThat(server.getRequestCount()).isEqualTo(2);
    }

    @Test
    void emptyAnswerWithoutLengthLimitIsNotRetriedAndNamesTheFinishReason() {
        server.enqueue(json(200, """
                {"choices":[{"finish_reason":"stop","message":{"content":"   "}}]}"""));
        assertThatThrownBy(() -> client.chat(endpoint(5), "m", List.of(Message.user("x")), new ChatOptions(100, 0, false)))
                .isInstanceOf(AiException.class)
                .hasMessageContaining("enthält keinen Text (finish_reason: stop)");
        assertThat(server.getRequestCount()).isEqualTo(1);
    }

    @Test
    void contentAsListOfPartsIsJoined() {
        server.enqueue(json(200, """
                {"choices":[{"message":{"content":[{"type":"reasoning","text":"intern"},
                  {"type":"text","text":"- Eins"},{"type":"text","text":" und zwei"}]}}]}"""));
        ChatResult result = client.chat(endpoint(5), "m", List.of(Message.user("x")), new ChatOptions(100, 0, false));
        assertThat(result.content()).isEqualTo("- Eins und zwei");
    }

    @Test
    void streamWithOnlyReasoningIsRetriedWithReserve() throws Exception {
        String thinking = """
                data: {"choices":[{"delta":{"role":"assistant","content":"","reasoning":"Hmm, "}}]}

                data: {"choices":[{"delta":{"reasoning":"ich überlege"},"finish_reason":"length"}]}

                data: [DONE]

                """;
        String answer = """
                data: {"choices":[{"delta":{"content":"- Antwort"},"finish_reason":"stop"}]}

                data: [DONE]

                """;
        server.enqueue(new MockResponse.Builder().code(200).addHeader("Content-Type", "text/event-stream").body(thinking).build());
        server.enqueue(new MockResponse.Builder().code(200).addHeader("Content-Type", "text/event-stream").body(answer).build());
        List<String> deltas = new ArrayList<>();
        ChatResult result = client.chatStream(endpoint(5), "m", List.of(Message.user("x")),
                new ChatOptions(800, 0.2, false), deltas::add);
        assertThat(deltas).containsExactly("- Antwort");
        assertThat(result.content()).isEqualTo("- Antwort");
        assertThat(maxTokensOf(server.takeRequest())).isEqualTo(800);
        assertThat(maxTokensOf(server.takeRequest())).isEqualTo(800 + OpenAiCompatibleClient.REASONING_RESERVE);
    }

    // Streaming: der Timeout begrenzt Leerlauf, nicht die ganze Antwort

    private static String sseLines(int count) {
        StringBuilder sse = new StringBuilder();
        for (int i = 0; i < count; i++) {
            sse.append("data: {\"choices\":[{\"delta\":{\"content\":\"Teil ").append(i).append(" \"}}]}\n\n");
        }
        return sse.append("data: [DONE]\n\n").toString();
    }

    @Test
    void streamMayTakeLongerThanTheTimeoutWhileDataKeepsComing() {
        String sse = sseLines(12);
        // etwa 60 Bytes alle 250 ms: insgesamt rund 3 s bei 1 s Timeout
        server.enqueue(new MockResponse.Builder().code(200).addHeader("Content-Type", "text/event-stream")
                .body(sse).throttleBody(60, 250, TimeUnit.MILLISECONDS).build());
        long start = System.nanoTime();
        ChatResult result = client.chatStream(endpoint(1), "m", List.of(Message.user("x")),
                new ChatOptions(100, 0, false), d -> { });
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isGreaterThan(Duration.ofMillis(1500));
        assertThat(result.content()).startsWith("Teil 0 Teil 1").endsWith("Teil 11 ");
    }

    @Test
    void streamThatStallsEndsWithIdleTimeout() {
        // throttleBody zählt die Header mit: 300 Bytes reichen für Header und erste Zeile, dann 4 s Pause
        String first = ": " + "x".repeat(100) + "\n\ndata: {\"choices\":[{\"delta\":{\"content\":\"Anfang\"}}]}\n\n";
        server.enqueue(new MockResponse.Builder().code(200).addHeader("Content-Type", "text/event-stream")
                .body(first + sseLines(3)).throttleBody(300, 4, TimeUnit.SECONDS).build());
        List<String> deltas = new ArrayList<>();
        assertThatThrownBy(() -> client.chatStream(endpoint(1), "m", List.of(Message.user("x")),
                new ChatOptions(100, 0, false), deltas::add))
                .isInstanceOf(AiException.class)
                .hasMessageContaining("1 s lang nichts mehr gesendet")
                .extracting(e -> ((AiException) e).getReason()).isEqualTo(AiException.Reason.TIMEOUT);
        assertThat(deltas).as("vor der Pause angekommen, danach nichts mehr").startsWith("Anfang")
                .doesNotContain("Teil 2 ");
    }

    @Test
    void streamWaitsOnlyTheTimeoutForTheResponseToBegin() {
        server.enqueue(new MockResponse.Builder().code(200).addHeader("Content-Type", "text/event-stream")
                .body(sseLines(1)).headersDelay(3, TimeUnit.SECONDS).build());
        assertThatThrownBy(() -> client.chatStream(endpoint(1), "m", List.of(Message.user("x")),
                new ChatOptions(100, 0, false), d -> { }))
                .isInstanceOf(AiException.class)
                .hasMessageContaining("nicht rechtzeitig")
                .extracting(e -> ((AiException) e).getReason()).isEqualTo(AiException.Reason.TIMEOUT);
    }

    @Test
    void streamSendsHeadersAndMapsHttpErrors() throws Exception {
        server.enqueue(json(401, "{\"error\":{\"message\":\"No auth credentials found\"}}"));
        assertThatThrownBy(() -> client.chatStream(endpoint(5), "m", List.of(Message.user("x")),
                new ChatOptions(100, 0, false), d -> { }))
                .isInstanceOf(AiException.class)
                .hasMessageContaining("lehnt den API-Schlüssel ab (HTTP 401)")
                .hasMessageNotContaining(KEY);
        RecordedRequest request = server.takeRequest();
        assertThat(request.getHeaders().get("Authorization")).isEqualTo("Bearer " + KEY);
        assertThat(request.getHeaders().get("X-OpenRouter-Title")).isEqualTo("RSS Reader");
        assertThat(request.getHeaders().get("Content-Type")).startsWith("application/json");
        assertThat(json.readTree(request.getBody().utf8()).path("stream").asBoolean()).isTrue();
    }

    // OpenRouter: Nachdenken nach den Angaben der Modellliste abschalten oder klein halten

    private static final String CATALOG = """
            {"data":[
              {"id":"nvidia/denker","reasoning":{"mandatory":false}},
              {"id":"anthropic/stufen","reasoning":{"mandatory":false,"supported_efforts":["max","high","low","none"]}},
              {"id":"x/pflicht","reasoning":{"mandatory":true,"supported_efforts":["high","medium","low"]}},
              {"id":"x/pflicht-ohne-stufen","reasoning":{"mandatory":true}},
              {"id":"x/klassisch"}]}""";

    /** Behandelt den Testserver wie OpenRouter. */
    private OpenAiCompatibleClient openRouterClient() {
        return new OpenAiCompatibleClient(json, Duration.ofMillis(10), Duration.ofSeconds(5)) {
            @Override
            boolean providesReasoningInfo(AiEndpoint endpoint) {
                return true;
            }
        };
    }

    private JsonNode chatRequestWith(OpenAiCompatibleClient c, String model) throws Exception {
        server.enqueue(json(200, "{\"choices\":[{\"finish_reason\":\"stop\",\"message\":{\"content\":\"ok\"}}]}"));
        c.chat(endpoint(5), model, List.of(Message.user("x")), new ChatOptions(100, 0, false));
        RecordedRequest request = server.takeRequest();
        if (request.getUrl().encodedPath().equals("/api/v1/models")) {
            request = server.takeRequest(); // die Modellliste kommt vor dem ersten Chat
        }
        assertThat(request.getUrl().encodedPath()).isEqualTo("/api/v1/chat/completions");
        return json.readTree(request.getBody().utf8());
    }

    @Test
    void openRouterReasoningIsSwitchedOffOrMinimizedFromTheModelList() throws Exception {
        OpenAiCompatibleClient c = openRouterClient();
        server.enqueue(json(200, CATALOG));
        JsonNode first = chatRequestWith(c, "nvidia/denker");
        assertThat(first.path("reasoning").toString()).isEqualTo("{\"enabled\":false}");

        assertThat(chatRequestWith(c, "anthropic/stufen").path("reasoning").toString())
                .isEqualTo("{\"effort\":\"none\"}");
        assertThat(chatRequestWith(c, "x/pflicht").path("reasoning").toString())
                .isEqualTo("{\"effort\":\"low\"}");
        assertThat(chatRequestWith(c, "x/pflicht-ohne-stufen").has("reasoning")).isFalse();
        assertThat(chatRequestWith(c, "x/klassisch").has("reasoning")).isFalse();
        assertThat(chatRequestWith(c, "x/unbekannt").has("reasoning")).isFalse();
        assertThat(server.getRequestCount()).as("Modellliste nur einmal").isEqualTo(7);
    }

    @Test
    void withoutModelListChatStillWorksWithoutReasoningParameter() throws Exception {
        OpenAiCompatibleClient c = openRouterClient();
        server.enqueue(json(503, "{\"error\":{\"message\":\"down\"}}"));
        JsonNode body = chatRequestWith(c, "nvidia/denker");
        assertThat(body.has("reasoning")).isFalse();
    }

    @Test
    void otherProvidersGetNoModelListRequestAndNoReasoningParameter() throws Exception {
        assertThat(client.providesReasoningInfo(new AiEndpoint("https://openrouter.ai/api/v1", null, null, null, 5)))
                .isTrue();
        assertThat(client.providesReasoningInfo(new AiEndpoint("http://localhost:11434/v1", null, null, null, 5)))
                .isFalse();
        JsonNode body = chatRequestWith(client, "nvidia/denker");
        assertThat(body.has("reasoning")).isFalse();
        assertThat(server.getRequestCount()).isEqualTo(1);
    }
}
