package de.example.reader.web;

import de.example.reader.domain.Article;
import de.example.reader.support.IntegrationTest;
import mockwebserver3.MockResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Endpunkte unter {@code /api/ai} (Abschnitt 9). */
@AutoConfigureMockMvc
class AiApiTest extends IntegrationTest {

    private static final String KEY = "sk-api-test-abcdefgh9876";

    @Autowired
    MockMvc mvc;

    private static String json(String body) {
        return body.replace('\'', '"');
    }

    private void provider() {
        serve("/v1/models", () -> new MockResponse.Builder().code(200).addHeader("Content-Type", "application/json")
                .body("{\"data\":[{\"id\":\"test/chat\"}]}").build());
        serve("/v1/chat/completions", () -> new MockResponse.Builder().code(200)
                .addHeader("Content-Type", "text/event-stream")
                .body("data: {\"choices\":[{\"delta\":{\"content\":\"- Kernpunkt\"}}]}\n\ndata: [DONE]\n\n").build());
    }

    private void configure(String features) throws Exception {
        mvc.perform(put("/api/ai/settings").contentType(MediaType.APPLICATION_JSON).content(json(
                        "{'enabled':true,'chatBaseUrl':'" + url("/v1") + "','chatApiKey':'" + KEY + "',"
                                + "'chatModel':'test/chat','features':" + features + "}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.chatApiKeySet").value(true))
                .andExpect(jsonPath("$.chatApiKeyHint").value("…9876"))
                .andExpect(content().string(not(containsString(KEY))));
    }

    @Test
    void settingsHideKeyAndValidateInput() throws Exception {
        mvc.perform(get("/api/ai/settings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false))
                .andExpect(jsonPath("$.chatBaseUrl").value("https://openrouter.ai/api/v1"))
                .andExpect(jsonPath("$.embeddingDimensions").value(1024))
                .andExpect(jsonPath("$.dailyChatLimit").value(200))
                .andExpect(jsonPath("$.language").value("Deutsch"))
                .andExpect(jsonPath("$.chatApiKeySet").value(false))
                .andExpect(jsonPath("$.features.summary").value(false));
        mvc.perform(put("/api/ai/settings").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'chatBaseUrl':'http://example.com/v1'}")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(containsString("https")));
        mvc.perform(put("/api/ai/settings").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'embeddingDimensions':0}")))
                .andExpect(status().isBadRequest());
        provider();
        configure("{'summary':true}");
        mvc.perform(get("/api/ai/settings")).andExpect(content().string(not(containsString(KEY))));
        mvc.perform(get("/api/ai/models")).andExpect(jsonPath("$[0]").value("test/chat"));
    }

    @Test
    void statusExplainsWhyFeaturesAreUnavailable() throws Exception {
        mvc.perform(get("/api/ai/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false))
                .andExpect(jsonPath("$.features.summary.reason").value("Die KI-Funktionen sind ausgeschaltet."))
                .andExpect(jsonPath("$.restartRequired").value(false))
                .andExpect(jsonPath("$.usage.dailyChatLimit").value(200));
        provider();
        configure("{'summary':true}");
        mvc.perform(get("/api/ai/status"))
                .andExpect(jsonPath("$.features.summary.enabled").value(true))
                .andExpect(jsonPath("$.features.summary.reason").doesNotExist())
                .andExpect(jsonPath("$.features.digest.reason").value(containsString("ausgeschaltet")))
                .andExpect(jsonPath("$.features.similar.reason").value("Kein Embedding-Modell eingestellt."));
        Article article = article(feed("https://a.example/feed", "A", null), "Neuer Kernel", "Treiber.", Instant.now());
        mvc.perform(get("/api/ai/articles/" + article.getId() + "/similar"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Kein Embedding-Modell eingestellt."));
        mvc.perform(post("/api/ai/test"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.models.ok").value(true))
                .andExpect(jsonPath("$.embeddings.ok").value(false));
    }

    @Test
    void summaryStreamsAsServerSentEventsAndIsStored() throws Exception {
        provider();
        configure("{'summary':true}");
        Article article = article(feed("https://a.example/feed", "A", null), "Neuer Kernel", "Treiber.", Instant.now());
        String path = "/api/ai/articles/" + article.getId() + "/summary";
        mvc.perform(get(path).accept(MediaType.APPLICATION_JSON)).andExpect(status().isNoContent());

        MvcResult started = mvc.perform(get(path).accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(request().asyncStarted())
                .andReturn();
        started.getAsyncResult(10_000);
        String body = mvc.perform(asyncDispatch(started)).andReturn().getResponse().getContentAsString();
        assertThat(body).contains("event:delta").contains("- Kernpunkt").contains("event:done");

        mvc.perform(get(path).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary").value("- Kernpunkt"))
                .andExpect(jsonPath("$.cached").value(true))
                .andExpect(jsonPath("$.model").value("test/chat"));
        mvc.perform(get("/api/ai/status")).andExpect(jsonPath("$.usage.chatRequests").value(1));
    }

    @Test
    void streamReportsFailuresAsEvents() throws Exception {
        provider();
        configure("{'summary':false}");
        Article article = article(feed("https://a.example/feed", "A", null), "Neuer Kernel", "Treiber.", Instant.now());
        MvcResult started = mvc.perform(get("/api/ai/articles/" + article.getId() + "/summary")
                        .accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(request().asyncStarted())
                .andReturn();
        started.getAsyncResult(10_000);
        String body = mvc.perform(asyncDispatch(started)).andReturn().getResponse().getContentAsString();
        assertThat(body).contains("event:failure").contains("ausgeschaltet");
    }

    private String sse(MvcResult started) throws Exception {
        started.getAsyncResult(10_000);
        return mvc.perform(asyncDispatch(started)).andReturn().getResponse().getContentAsString();
    }

    @Test
    void translationAndQuestionsStreamAndStatusListsTier3() throws Exception {
        provider();
        configure("{'translation':true,'ask':true,'readAloud':true}");
        mvc.perform(get("/api/ai/status"))
                .andExpect(jsonPath("$.features.translation.enabled").value(true))
                .andExpect(jsonPath("$.features.translation.reason").doesNotExist())
                .andExpect(jsonPath("$.features.readAloud.enabled").value(true))
                .andExpect(jsonPath("$.features.ranking.enabled").value(false))
                .andExpect(jsonPath("$.features.filterRules.reason").value(containsString("ausgeschaltet")))
                .andExpect(jsonPath("$.outputLanguage").value("de"))
                .andExpect(jsonPath("$.ranking.minPositives").value(50));

        Article article = article(feed("https://a.example/feed", "A", null), "Kernel news", "Drivers.", Instant.now());
        String path = "/api/ai/articles/" + article.getId() + "/translation";
        mvc.perform(get(path).accept(MediaType.APPLICATION_JSON)).andExpect(status().isNoContent());
        assertThat(sse(mvc.perform(get(path).accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(request().asyncStarted()).andReturn()))
                .contains("event:delta").contains("event:done");
        mvc.perform(get(path).accept(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.translation").value("- Kernpunkt"))
                .andExpect(jsonPath("$.cached").value(true));

        // Ohne gemerkte Artikel antwortet die App selbst, ohne Anbieter
        String answer = sse(mvc.perform(post("/api/ai/ask").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'question':'Was gibt es Neues?'}")).accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(request().asyncStarted()).andReturn());
        assertThat(answer).contains("event:done").contains("keine Artikel mit Stern");
        String empty = sse(mvc.perform(post("/api/ai/ask").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'question':' '}")).accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(request().asyncStarted()).andReturn());
        assertThat(empty).contains("event:failure");
    }

    @Test
    void signalsAreValidatedAndAcceptedAsBeacon() throws Exception {
        provider();
        configure("{'ranking':true}");
        Article article = article(feed("https://a.example/feed", "A", null), "Neuer Kernel", "Treiber.", Instant.now());
        mvc.perform(post("/api/ai/signals").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'signals':[{'articleId':" + article.getId() + ",'type':'EXPAND'},"
                                + "{'articleId':999999,'type':'SKIPPED'}]}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recorded").value(1));
        mvc.perform(post("/api/ai/signals").contentType(MediaType.TEXT_PLAIN)
                        .content(json("{'signals':[{'articleId':" + article.getId() + ",'type':'OPEN_ORIGINAL'}]}")))
                .andExpect(jsonPath("$.recorded").value(1));
        mvc.perform(post("/api/ai/signals").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'signals':[{'articleId':1,'type':'LIKE'}]}")))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/ai/signals").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/ai/status")).andExpect(jsonPath("$.ranking.positives").value(1));
        mvc.perform(post("/api/ai/ranking/train"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reason").value(containsString("Embedding-Modell")));
        mvc.perform(get("/api/articles").param("sort", "relevance").param("starred", "true"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void digestAndSearchValidateParameters() throws Exception {
        provider();
        configure("{'digest':true}");
        mvc.perform(post("/api/ai/digest").contentType(MediaType.APPLICATION_JSON).content(json("{'since':'gestern'}")))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/ai/digest").contentType(MediaType.APPLICATION_JSON).content(json("{'since':'3d'}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.inputCount").value(0));
        mvc.perform(get("/api/search").param("q", "Kernel").param("mode", "wild"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/search").param("q", "Kernel").param("mode", "hybrid"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("fulltext"));
    }
}
