package de.example.reader.ai;

import de.example.reader.ai.OpenAiCompatibleClient.ChatOptions;
import de.example.reader.ai.OpenAiCompatibleClient.ChatResult;
import de.example.reader.ai.OpenAiCompatibleClient.EmbeddingResult;
import de.example.reader.ai.OpenAiCompatibleClient.Message;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Optionaler Test gegen OpenRouter (Abschnitt 9, Tests). Läuft nur mit gesetztem {@code OPENROUTER_API_KEY};
 * die Modelle lassen sich über {@code OPENROUTER_CHAT_MODEL} und {@code OPENROUTER_EMBEDDING_MODEL} wählen.
 * Kostet einige Tokens.
 */
@EnabledIfEnvironmentVariable(named = "OPENROUTER_API_KEY", matches = ".+")
class OpenRouterLiveTest {

    private static final int DIMENSIONS = 1024;

    private OpenAiCompatibleClient client;
    private AiEndpoint endpoint;
    private String chatModel;
    private String embeddingModel;

    @BeforeEach
    void setUp() {
        client = new OpenAiCompatibleClient(JsonMapper.builder().build(), Duration.ofSeconds(1), Duration.ofSeconds(30));
        endpoint = new AiEndpoint(AiSettings.DEFAULT_BASE_URL, System.getenv("OPENROUTER_API_KEY"), null,
                "RSS Reader (Test)", 60);
        chatModel = env("OPENROUTER_CHAT_MODEL", "openai/gpt-4o-mini");
        embeddingModel = env("OPENROUTER_EMBEDDING_MODEL", "openai/text-embedding-3-small");
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }

    @Test
    void modelsChatStreamAndEmbeddingsWork() {
        assertThat(client.models(endpoint)).contains(chatModel);

        List<Message> messages = List.of(Message.user("Antworte nur mit dem Wort OK."));
        ChatResult chat = client.chat(endpoint, chatModel, messages, new ChatOptions(10, 0, false));
        assertThat(chat.content()).containsIgnoringCase("ok");

        List<String> deltas = new ArrayList<>();
        ChatResult streamed = client.chatStream(endpoint, chatModel, messages, new ChatOptions(10, 0, false), deltas::add);
        assertThat(deltas).isNotEmpty();
        assertThat(String.join("", deltas)).isEqualTo(streamed.content());

        EmbeddingResult embeddings = client.embed(endpoint, embeddingModel, DIMENSIONS,
                List.of("Vulkanausbruch auf Island", "Lava fließt ins Meer", "Neuer Linux-Kernel"));
        assertThat(embeddings.vectors()).hasSize(3).allSatisfy(v -> assertThat(v).hasSize(DIMENSIONS));
        float[] volcano = AiText.normalize(embeddings.vectors().get(0));
        float[] lava = AiText.normalize(embeddings.vectors().get(1));
        float[] kernel = AiText.normalize(embeddings.vectors().get(2));
        assertThat(AiText.dot(volcano, lava)).isGreaterThan(AiText.dot(volcano, kernel));
    }
}
