package de.example.reader.video;

import de.example.reader.ai.AiFeatures;
import de.example.reader.ai.AiSettings;
import de.example.reader.ai.AiSettingsService;
import de.example.reader.ai.AiSettingsUpdate;
import de.example.reader.domain.Article;
import de.example.reader.domain.Feed;
import de.example.reader.domain.VideoTranscript;
import de.example.reader.domain.VideoTranscriptStatus;
import de.example.reader.repository.VideoTranscriptRepository;
import de.example.reader.service.ApiException;
import de.example.reader.service.FeedService;
import de.example.reader.support.IntegrationTest;
import mockwebserver3.Dispatcher;
import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.RecordedRequest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** YouTube-Feeds, Transkripte und Video-Zusammenfassungen gegen ein simuliertes YouTube und einen KI-Anbieter. */
@AutoConfigureMockMvc
class VideoSummaryTest extends IntegrationTest {

    static final String CHANNEL = "UCsXVk37bltHxD1rDPwtNM8Q";
    static final String OTHER_CHANNEL = "UCaaaaaaaaaaaaaaaaaaaaaa";
    static final JsonMapper JSON = JsonMapper.builder().build();

    /** Simuliert YouTube (Seiten und Feeds) und unter /v1 den KI-Anbieter. */
    static MockWebServer youtube;
    static final List<String> FEED_REQUESTS = new CopyOnWriteArrayList<>();
    static final List<JsonNode> CHATS = new CopyOnWriteArrayList<>();
    static final AtomicReference<String> FEED = new AtomicReference<>("");
    static final AtomicReference<String> REPLY = new AtomicReference<>("- Punkt eins\n- **Punkt** zwei");
    static final FakeTranscripts TRANSCRIPTS = new FakeTranscripts();

    @Autowired
    FeedService feeds;
    @Autowired
    VideoSummaryService videos;
    @Autowired
    VideoTranscriptRepository transcriptRepository;
    @Autowired
    AiSettingsService settings;
    @Autowired
    MockMvc mvc;

    /** Ersetzt yt-dlp: Antworten je Video-ID. */
    static class FakeTranscripts implements TranscriptSource {
        final Map<String, Object> answers = new ConcurrentHashMap<>();
        final List<String> calls = new CopyOnWriteArrayList<>();
        volatile String reason;
        /** Läuft während eines Abrufs, z. B. ein Knopfdruck in der Oberfläche. */
        volatile Consumer<String> duringFetch = id -> { };

        @Override
        public Optional<Transcript> fetch(String videoId) throws TranscriptException {
            calls.add(videoId);
            duringFetch.accept(videoId);
            Object answer = answers.get(videoId);
            if (answer instanceof TranscriptException e) {
                throw e;
            }
            return Optional.ofNullable((Transcript) answer);
        }

        @Override
        public String unavailableReason() {
            return reason;
        }
    }

    @TestConfiguration
    static class FakeTranscriptConfig {
        @Bean
        @Primary
        TranscriptSource fakeTranscripts() {
            return TRANSCRIPTS;
        }
    }

    @DynamicPropertySource
    static void youtubeBaseUrl(DynamicPropertyRegistry registry) throws IOException {
        if (youtube == null) {
            youtube = new MockWebServer();
            youtube.setDispatcher(new Dispatcher() {
                @Override
                public MockResponse dispatch(RecordedRequest request) {
                    String path = request.getUrl().encodedPath();
                    if (path.equals("/v1/chat/completions")) {
                        CHATS.add(JSON.readTree(request.getBody().utf8()));
                        return json("{\"choices\":[{\"message\":{\"content\":" + JSON.writeValueAsString(REPLY.get())
                                + "}}],\"usage\":{\"prompt_tokens\":900,\"completion_tokens\":60}}");
                    }
                    return switch (path) {
                        case "/feeds/videos.xml" -> {
                            FEED_REQUESTS.add(request.getUrl().encodedQuery());
                            yield new MockResponse.Builder().code(200).addHeader("Content-Type", "application/atom+xml")
                                    .body(FEED.get()).build();
                        }
                        case "/watch" -> html("<html><script>var ytInitialData = {\"channelId\":\"" + CHANNEL
                                + "\"};</script></html>");
                        case "/@anderer" -> html("<html><head><link rel=\"alternate\" type=\"application/rss+xml\" "
                                + "title=\"RSS\" href=\"" + youtube.url("/feeds/videos.xml?channel_id=" + OTHER_CHANNEL)
                                + "\"></head></html>");
                        default -> new MockResponse.Builder().code(404).build();
                    };
                }
            });
            youtube.start();
        }
        registry.add("reader.youtube.base-url", () -> youtube.url("/").toString());
    }

    @AfterAll
    static void stopYoutube() {
        youtube.close();
        youtube = null;
    }

    private static MockResponse json(String body) {
        return new MockResponse.Builder().code(200).addHeader("Content-Type", "application/json").body(body).build();
    }

    private static MockResponse html(String body) {
        return new MockResponse.Builder().code(200).addHeader("Content-Type", "text/html; charset=utf-8").body(body)
                .build();
    }

    private static String yt(String path) {
        return youtube.url(path).toString();
    }

    /** Ein Feed wie von YouTube, mit {@code media:group} und ohne {@code content}. */
    static String atomFeed(String channelId, String... entries) {
        StringBuilder sb = new StringBuilder("""
                <?xml version="1.0" encoding="UTF-8"?>
                <feed xmlns:yt="http://www.youtube.com/xml/schemas/2015" xmlns:media="http://search.yahoo.com/mrss/" \
                xmlns="http://www.w3.org/2005/Atom">
                 <id>yt:channel:%s</id>
                 <title>Kanal</title>
                 <link rel="alternate" href="https://www.youtube.com/channel/%s"/>
                """.formatted(channelId, channelId));
        for (String entry : entries) {
            sb.append(entry);
        }
        return sb.append("</feed>").toString();
    }

    static String entry(String videoId, String title, Instant published, String description) {
        return """
                 <entry>
                  <id>yt:video:%1$s</id>
                  <yt:videoId>%1$s</yt:videoId>
                  <title>%2$s</title>
                  <link rel="alternate" href="https://www.youtube.com/watch?v=%1$s"/>
                  <author><name>Kanal</name></author>
                  <published>%3$s</published>
                  <updated>%3$s</updated>
                  <media:group>
                   <media:title>%2$s</media:title>
                   <media:thumbnail url="https://i1.ytimg.com/vi/%1$s/hqdefault.jpg" width="480" height="360"/>
                   <media:description>%4$s</media:description>
                  </media:group>
                 </entry>
                """.formatted(videoId, title, published.truncatedTo(ChronoUnit.SECONDS), description);
    }

    @BeforeEach
    void resetFakes() {
        FEED_REQUESTS.clear();
        CHATS.clear();
        TRANSCRIPTS.answers.clear();
        TRANSCRIPTS.calls.clear();
        TRANSCRIPTS.reason = null;
        TRANSCRIPTS.duringFetch = id -> { };
        REPLY.set("- Punkt eins\n- **Punkt** zwei");
        jdbc.execute("delete from video_transcript");
    }

    private void enable(boolean videoSummaries) {
        settings.update(new AiSettingsUpdate(true, yt("/v1"), "sk-video-test-12345678", "test/chat", null, null, null,
                null, AiSettings.DEFAULT_DIMENSIONS, null, null, 10, 10, 200, "Deutsch", null,
                new AiFeatures(false, false, false, false, false, false, false, false, false, false, false, false,
                        videoSummaries)));
    }

    private Feed subscribeChannel(String... entries) {
        FEED.set(atomFeed(CHANNEL, entries));
        return feeds.subscribe(yt("/channel/" + CHANNEL), null);
    }

    private Long articleId(String videoId) {
        return jdbc.queryForObject("select id from article where link = ?", Long.class,
                "https://www.youtube.com/watch?v=" + videoId);
    }

    @Test
    void subscribesChannelPlaylistVideoAndHandleAddresses() {
        Instant now = Instant.now();
        Feed channel = subscribeChannel(entry("vid00000001", "Vulkane", now, "Alles über Vulkane.\nMit Links."));
        assertThat(channel.getFeedUrl()).isEqualTo(yt("/feeds/videos.xml?channel_id=" + CHANNEL));
        assertThat(FEED_REQUESTS).containsExactly("channel_id=" + CHANNEL);

        // YouTube-Feeds haben nur media:description: sie wird zum Inhalt
        Article video = reload(articleId("vid00000001"));
        assertThat(video.getContent()).contains("Alles über Vulkane.").contains("Mit Links.");
        assertThat(video.getVideoDurationSeconds()).isZero();
        assertThat(video.getImageUrl()).isEqualTo("https://i1.ytimg.com/vi/vid00000001/hqdefault.jpg");

        // Ein Video führt zum Feed seines Kanals, der schon abonniert ist
        assertThatThrownBy(() -> feeds.subscribe(yt("/watch?v=vid00000001"), null))
                .isInstanceOf(ApiException.class).hasMessage(FeedService.DUPLICATE_MESSAGE);
        // Ohne Shorts ist es ein anderer Feed
        Feed noShorts = feeds.subscribe(yt("/watch?v=vid00000001"), null, true);
        assertThat(noShorts.getFeedUrl()).isEqualTo(yt("/feeds/videos.xml?playlist_id=UULFsXVk37bltHxD1rDPwtNM8Q"));

        Feed playlist = feeds.subscribe(yt("/playlist?list=PLFs4vir_WsTzcfD7ZE8uO3yX-GCKUk9xZ"), null);
        assertThat(playlist.getFeedUrl()).isEqualTo(yt("/feeds/videos.xml?playlist_id=PLFs4vir_WsTzcfD7ZE8uO3yX-GCKUk9xZ"));

        // @name: die Seite verweist auf den Feed (Feed-Erkennung), daraus wird der Feed ohne Shorts
        Feed handle = feeds.subscribe(yt("/@anderer"), null, true);
        assertThat(handle.getFeedUrl()).isEqualTo(yt("/feeds/videos.xml?playlist_id=UULFaaaaaaaaaaaaaaaaaaaaaa"));
    }

    @Test
    void summarizesNewVideosFromTheirTranscriptsInTheBackground() throws Exception {
        Instant now = Instant.now();
        subscribeChannel(
                entry("vid00000001", "Vulkane", now.minus(Duration.ofHours(1)), "Beschreibung mit Werbung"),
                entry("vid00000002", "Noch ohne Untertitel", now.minus(Duration.ofHours(2)), "Neu"),
                entry("vid00000003", "Gesperrt", now.minus(Duration.ofHours(3)), "Gesperrt"),
                entry("vid00000004", "Alt", now.minus(Duration.ofDays(10)), "Alt"));
        TRANSCRIPTS.answers.put("vid00000001", new TranscriptSource.Transcript("en-orig",
                "today we talk about volcanoes and why they erupt"));
        TRANSCRIPTS.answers.put("vid00000003", new TranscriptSource.TranscriptException(
                "yt-dlp ist fehlgeschlagen: Video unavailable"));

        // Ausgeschaltet: nichts passiert
        assertThat(videos.process()).isZero();
        assertThat(TRANSCRIPTS.calls).isEmpty();

        enable(true);
        assertThat(videos.process()).isEqualTo(1);
        assertThat(TRANSCRIPTS.calls).containsExactlyInAnyOrder("vid00000001", "vid00000002", "vid00000003");
        assertThat(CHATS).hasSize(1);
        String prompt = CHATS.getFirst().path("messages").get(1).path("content").asString();
        assertThat(prompt).contains("Transkript", "Titel: Vulkane", "today we talk about volcanoes")
                .doesNotContain("Beschreibung mit Werbung");
        assertThat(CHATS.getFirst().path("model").asString()).isEqualTo("test/chat");

        VideoTranscript ok = transcriptRepository.findById(articleId("vid00000001")).orElseThrow();
        assertThat(ok.getStatus()).isEqualTo(VideoTranscriptStatus.OK);
        assertThat(ok.getLanguage()).isEqualTo("en-orig");
        assertThat(ok.getSummary()).isEqualTo("- Punkt eins\n- **Punkt** zwei");
        assertThat(ok.getSummaryModel()).isEqualTo("test/chat");
        VideoTranscript missing = transcriptRepository.findById(articleId("vid00000002")).orElseThrow();
        assertThat(missing.getStatus()).isEqualTo(VideoTranscriptStatus.MISSING);
        assertThat(missing.getNextAttemptAt()).isCloseTo(now.plus(VideoSummaryService.MISSING_RETRY), within(1, ChronoUnit.MINUTES));
        VideoTranscript failed = transcriptRepository.findById(articleId("vid00000003")).orElseThrow();
        assertThat(failed.getStatus()).isEqualTo(VideoTranscriptStatus.FAILED);
        assertThat(failed.getError()).isEqualTo("yt-dlp ist fehlgeschlagen: Video unavailable");
        assertThat(transcriptRepository.findById(articleId("vid00000004"))).isEmpty();

        // Nichts fällig: kein weiterer Aufruf
        TRANSCRIPTS.calls.clear();
        assertThat(videos.process()).isZero();
        assertThat(TRANSCRIPTS.calls).isEmpty();
        assertThat(CHATS).hasSize(1);

        // Anzeige: im Artikel die Kernpunkte, in der Liste als Anrisstext
        Long id = articleId("vid00000001");
        mvc.perform(get("/api/articles/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.video.videoId").value("vid00000001"))
                .andExpect(jsonPath("$.video.status").value("OK"))
                .andExpect(jsonPath("$.video.summary").value("- Punkt eins\n- **Punkt** zwei"));
        mvc.perform(get("/api/articles/" + articleId("vid00000003")))
                .andExpect(jsonPath("$.video.status").value("FAILED"))
                .andExpect(jsonPath("$.video.error").value("yt-dlp ist fehlgeschlagen: Video unavailable"));
        mvc.perform(get("/api/articles"))
                .andExpect(jsonPath("$.items[0].id").value(id))
                .andExpect(jsonPath("$.items[0].videoSummary").value(true))
                .andExpect(jsonPath("$.items[0].summary").value("Punkt eins · Punkt zwei"))
                .andExpect(jsonPath("$.items[1].videoSummary").value(false))
                .andExpect(jsonPath("$.items[1].summary").value("Neu"));
        mvc.perform(get("/api/articles/" + id + "/video/transcript"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.language").value("en-orig"))
                .andExpect(jsonPath("$.text").value("today we talk about volcanoes and why they erupt"));
        mvc.perform(get("/api/articles/" + articleId("vid00000002") + "/video/transcript"))
                .andExpect(status().isNotFound());
    }

    @Test
    void retriesMissingTranscriptsOnlyAFewTimes() {
        enable(true);
        subscribeChannel(entry("vid00000002", "Noch ohne Untertitel", Instant.now(), "Neu"));
        Long id = articleId("vid00000002");
        for (int i = 0; i < VideoSummaryService.MAX_MISSING_ATTEMPTS + 2; i++) {
            jdbc.update("update video_transcript set next_attempt_at = ? where next_attempt_at is not null",
                    java.sql.Timestamp.from(Instant.now().minusSeconds(1)));
            videos.process();
        }
        assertThat(TRANSCRIPTS.calls).hasSize(VideoSummaryService.MAX_MISSING_ATTEMPTS);
        VideoTranscript t = transcriptRepository.findById(id).orElseThrow();
        assertThat(t.getAttempts()).isEqualTo(VideoSummaryService.MAX_MISSING_ATTEMPTS);
        assertThat(t.getNextAttemptAt()).isNull();

        // Später auf Knopfdruck, wenn es Untertitel gibt
        TRANSCRIPTS.answers.put("vid00000002", new TranscriptSource.Transcript("de", "heute geht es um Kernel"));
        VideoSummaryService.VideoState state = videos.summarizeNow(id, false);
        assertThat(state.status()).isEqualTo(VideoTranscriptStatus.OK);
        assertThat(state.summary()).isEqualTo("- Punkt eins\n- **Punkt** zwei");
        // Vorhandene Zusammenfassung kostet nichts, außer sie wird neu angefordert
        videos.summarizeNow(id, false);
        assertThat(CHATS).hasSize(1);
        REPLY.set("- Neu");
        assertThat(videos.summarizeNow(id, true).summary()).isEqualTo("- Neu");
        assertThat(CHATS).hasSize(2);
    }

    @Test
    void manualSummaryExplainsWhyItCannotRun() throws Exception {
        Feed feed = subscribeChannel(entry("vid00000005", "Gesperrt", Instant.now(), "x"));
        Long video = articleId("vid00000005");
        Article other = article(feed, "Kein Video", "Text", Instant.now());

        mvc.perform(post("/api/articles/" + video + "/video/summary"))
                .andExpect(status().is4xxClientError())
                .andExpect(jsonPath("$.detail").value(containsString("ausgeschaltet")));

        enable(true);
        mvc.perform(post("/api/articles/" + other.getId() + "/video/summary"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Dieser Artikel ist kein YouTube-Video."));
        mvc.perform(get("/api/articles/" + other.getId()))
                .andExpect(jsonPath("$.video").doesNotExist());

        TRANSCRIPTS.reason = "yt-dlp wurde nicht gefunden (yt-dlp). Bitte installieren oder reader.video.yt-dlp-command setzen.";
        mvc.perform(get("/api/ai/status"))
                .andExpect(jsonPath("$.features.videoSummaries.enabled").value(true))
                .andExpect(jsonPath("$.features.videoSummaries.reason").value(containsString("yt-dlp wurde nicht gefunden")));
        mvc.perform(post("/api/articles/" + video + "/video/summary"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(containsString("yt-dlp wurde nicht gefunden")));
        assertThat(videos.process()).isZero();
        assertThat(TRANSCRIPTS.calls).isEmpty();

        TRANSCRIPTS.reason = null;
        mvc.perform(post("/api/articles/" + video + "/video/summary"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Das Video hat (noch) keine Untertitel."));
        TRANSCRIPTS.answers.put("vid00000005", new TranscriptSource.Transcript("de", "Text"));
        mvc.perform(post("/api/articles/" + video + "/video/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OK"))
                .andExpect(jsonPath("$.summary").value("- Punkt eins\n- **Punkt** zwei"))
                .andExpect(jsonPath("$.model").value("test/chat"));
    }

    /**
     * Der Hintergrundjob lädt seine Liste vorab und braucht je Video bis zu Minuten. Was man in der Zeit von Hand
     * zusammenfasst, darf er weder überschreiben noch ein zweites Mal bezahlen.
     */
    @Test
    void backgroundRunKeepsWhatWasSummarizedByHandMeanwhile() {
        enable(true);
        subscribeChannel(entry("vid00000001", "Erstes", Instant.now(), "a"),
                entry("vid00000002", "Zweites", Instant.now().minusSeconds(60), "b"));
        videos.process(); // beide noch ohne Untertitel
        Long first = articleId("vid00000001");
        Long second = articleId("vid00000002");
        jdbc.update("update video_transcript set next_attempt_at = ? where article_id = ?",
                java.sql.Timestamp.from(Instant.now().minusSeconds(20)), first);
        jdbc.update("update video_transcript set next_attempt_at = ? where article_id = ?",
                java.sql.Timestamp.from(Instant.now().minusSeconds(10)), second);
        TRANSCRIPTS.calls.clear();
        TRANSCRIPTS.answers.put("vid00000002", new TranscriptSource.Transcript("de", "heute geht es um Kernel"));
        TRANSCRIPTS.duringFetch = id -> {
            if (id.equals("vid00000001")) {
                videos.summarizeNow(second, false);
                TRANSCRIPTS.answers.put("vid00000002", new TranscriptSource.TranscriptException("429"));
            }
        };

        videos.process();

        VideoTranscript t = transcriptRepository.findById(second).orElseThrow();
        assertThat(t.getStatus()).isEqualTo(VideoTranscriptStatus.OK);
        assertThat(t.getTranscript()).isEqualTo("heute geht es um Kernel");
        assertThat(t.getSummary()).isEqualTo("- Punkt eins\n- **Punkt** zwei");
        assertThat(TRANSCRIPTS.calls).containsExactly("vid00000001", "vid00000002");
        assertThat(CHATS).hasSize(1);
    }
}
