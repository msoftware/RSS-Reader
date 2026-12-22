package de.example.reader.ai;

import de.example.reader.domain.ActionType;
import de.example.reader.domain.Article;
import de.example.reader.domain.ConditionField;
import de.example.reader.domain.ConditionOperator;
import de.example.reader.domain.Feed;
import de.example.reader.domain.MatchMode;
import de.example.reader.domain.ReadingSignalType;
import de.example.reader.domain.SaveFolder;
import de.example.reader.repository.ArticleRow;
import de.example.reader.rules.RuleDefinition;
import de.example.reader.rules.RuleService;
import de.example.reader.rules.RuleTestResult;
import de.example.reader.service.ArticlePage;
import de.example.reader.service.ArticleQuery;
import de.example.reader.service.ArticleService;
import de.example.reader.service.FeedRefreshService;
import de.example.reader.service.FeedService;
import de.example.reader.service.SaveFolderService;
import de.example.reader.support.IntegrationTest;
import de.example.reader.web.dto.ArticleDto;
import mockwebserver3.Dispatcher;
import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.RecordedRequest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static de.example.reader.ai.AiFeaturesTest.JSON;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Stufe 3 der KI-Erweiterungen (FA-K.9 bis FA-K.13) gegen einen simulierten Anbieter. */
class AiTier3Test extends IntegrationTest {

    static MockWebServer provider;
    static final List<JsonNode> CHATS = new CopyOnWriteArrayList<>();
    static final AtomicReference<Function<JsonNode, MockResponse>> CHAT = new AtomicReference<>();
    static final AtomicReference<Integer> CHAT_STATUS = new AtomicReference<>();

    @Autowired
    AiSettingsService settings;
    @Autowired
    EmbeddingService embeddings;
    @Autowired
    TranslationService translations;
    @Autowired
    AuthorshipService authorship;
    @Autowired
    AskService asks;
    @Autowired
    SignalService signals;
    @Autowired
    RankingService ranking;
    @Autowired
    ArticleService articleService;
    @Autowired
    SaveFolderService saveFolders;
    @Autowired
    RuleService rules;
    @Autowired
    FeedService feedService;
    @Autowired
    FeedRefreshService refreshService;

    @BeforeAll
    static void startProvider() throws IOException {
        provider = new MockWebServer();
        provider.setDispatcher(new Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) {
                String path = request.getUrl().encodedPath();
                JsonNode body = request.getBodySize() == 0 ? null : JSON.readTree(request.getBody().utf8());
                return switch (path) {
                    case "/v1/models" -> AiFeaturesTest.json(200, "{\"data\":[{\"id\":\"test/chat\"}]}");
                    case "/v1/embeddings" -> AiFeaturesTest.embeddings(body);
                    case "/v1/chat/completions" -> {
                        CHATS.add(body);
                        Integer status = CHAT_STATUS.get();
                        yield status != null ? AiFeaturesTest.json(status, "{\"error\":{\"message\":\"kaputt\"}}")
                                : CHAT.get().apply(body);
                    }
                    default -> new MockResponse.Builder().code(404).build();
                };
            }
        });
        provider.start();
    }

    @AfterAll
    static void stopProvider() {
        provider.close();
    }

    @BeforeEach
    void reset() {
        CHATS.clear();
        CHAT_STATUS.set(null);
        CHAT.set(body -> AiFeaturesTest.streamed("Antwort"));
    }

    private void enable(AiFeatures features) {
        settings.update(new AiSettingsUpdate(true, provider.url("/v1").toString(), AiFeaturesTest.KEY, "test/chat",
                "test/cheap", null, null, "test/embed", AiSettings.DEFAULT_DIMENSIONS, null, null, 10, 10, 200,
                "Deutsch", null, features));
    }

    private static String userPrompt(JsonNode chat) {
        return chat.path("messages").get(1).path("content").asString();
    }

    // --- FA-K.12 Übersetzung ---

    @Test
    void recognisesLanguageAndTranslatesOnceStreamed() {
        enable(AiFeatures.ALL);
        Feed feed = feed("https://en.example/feed", "News", null);
        Article english = article(feed, "New kernel released", "The new kernel was released today and it brings "
                + "many drivers for graphics cards. It is the biggest release of the year, and the developers are "
                + "happy with the result. You can install it from the usual places.", Instant.now());
        Article german = article(feed, "Neuer Kernel", "Der neue Kernel ist heute erschienen und bringt viele "
                + "Treiber für Grafikkarten mit. Es ist das größte Update des Jahres, und die Entwickler sind mit dem "
                + "Ergebnis zufrieden. Man kann ihn wie gewohnt installieren.", Instant.now());
        assertThat(inTx(() -> ArticleDto.of(articleRepository.findById(english.getId()).orElseThrow(), List.of())
                .language())).isEqualTo("en");
        assertThat(inTx(() -> ArticleDto.of(articleRepository.findById(german.getId()).orElseThrow(), List.of())
                .language())).isEqualTo("de");

        CHAT.set(body -> AiFeaturesTest.streamed("Neuer Kernel veröffentlicht\n\n", "Der neue Kernel ist da."));
        List<String> deltas = new ArrayList<>();
        assertThat(translations.cached(english.getId())).isEmpty();
        TranslationService.Translation t = translations.translate(english.getId(), deltas::add);
        assertThat(t.text()).isEqualTo("Neuer Kernel veröffentlicht\n\nDer neue Kernel ist da.");
        assertThat(t.cached()).isFalse();
        assertThat(deltas).hasSize(2);
        assertThat(userPrompt(CHATS.getFirst())).contains("<article>", "Titel: New kernel released");

        assertThat(translations.cached(english.getId())).get()
                .extracting(TranslationService.Translation::cached).isEqualTo(true);
        assertThat(translations.translate(english.getId(), d -> { }).cached()).isTrue();
        assertThat(CHATS).hasSize(1);
    }

    // --- KI-Einschätzung ---

    private static final String LONG_TEXT = ("In today's rapidly evolving landscape, artificial intelligence is "
            + "transforming industries across the globe. It is important to note that these changes bring both "
            + "opportunities and challenges. ").repeat(5);

    /** Artikel mit langem Inhalt; der Anriss fasst nur 600 Zeichen. */
    private Article longArticle(Feed feed, String title) {
        Article article = article(feed, title, "Anriss", Instant.now());
        inTx(() -> {
            Article a = articleRepository.findById(article.getId()).orElseThrow();
            a.setContent("<p>" + LONG_TEXT + "</p>");
            return articleRepository.save(a);
        });
        return article;
    }

    @Test
    void assessesAuthorshipOnceAndStoresTheResult() {
        enable(AiFeatures.ALL);
        Feed feed = feed("https://ai-check.example/feed", "Blog", null);
        Article article = longArticle(feed, "The future of AI");
        assertThat(authorship.cached(article.getId())).isEmpty();

        CHAT.set(body -> AiFeaturesTest.chatReply("""
                ```json
                {"probability": "82", "summary": "Viele Floskeln, kaum Konkretes.",
                 "aiSignals": ["Floskeln", "gleichförmige Sätze", "keine Quellen", "zu viel"], "humanSignals": []}
                ```"""));
        AuthorshipService.Assessment a = authorship.assess(article.getId());
        assertThat(a.probability()).isEqualTo(82);
        assertThat(a.level()).isEqualTo("high");
        assertThat(a.summary()).isEqualTo("Viele Floskeln, kaum Konkretes.");
        assertThat(a.aiSignals()).containsExactly("Floskeln", "gleichförmige Sätze", "keine Quellen");
        assertThat(a.humanSignals()).isEmpty();
        assertThat(a.words()).isGreaterThan(AuthorshipService.MIN_WORDS);
        assertThat(a.excerptOnly()).isFalse();
        assertThat(a.cached()).isFalse();
        JsonNode request = CHATS.getFirst();
        assertThat(request.path("response_format").path("type").asString()).isEqualTo("json_object");
        assertThat(userPrompt(request)).contains("<article>", "Titel: The future of AI", "Quelle: Blog");

        assertThat(authorship.cached(article.getId())).get()
                .extracting(AuthorshipService.Assessment::probability).isEqualTo(82);
        assertThat(authorship.assess(article.getId()).cached()).isTrue();
        assertThat(CHATS).hasSize(1);
    }

    @Test
    void authorshipNeedsEnoughTextAndAValidAnswer() {
        enable(AiFeatures.ALL);
        Feed feed = feed("https://ai-check2.example/feed", "Blog", null);
        Article shortOne = article(feed, "Kurz", "Nur ein paar Wörter.", Instant.now());
        assertThatThrownBy(() -> authorship.assess(shortOne.getId()))
                .hasMessageContaining("zu wenig Text")
                .hasMessageContaining("mindestens 80");
        assertThat(CHATS).isEmpty();

        Article article = longArticle(feed, "Lang");
        CHAT.set(body -> AiFeaturesTest.chatReply("Ich denke, eher KI."));
        assertThatThrownBy(() -> authorship.assess(article.getId()))
                .isInstanceOf(AiException.class)
                .hasMessageContaining("keine gültige Einschätzung");
        assertThat(CHATS).as("einmal wiederholt").hasSize(2);

        enable(new AiFeatures(true, true, true, true, true, true, true));
        assertThatThrownBy(() -> authorship.assess(article.getId()))
                .hasMessageContaining("ausgeschaltet");
    }

    @Test
    void authorshipLevels() {
        assertThat(AuthorshipService.level(0)).isEqualTo("low");
        assertThat(AuthorshipService.level(34)).isEqualTo("low");
        assertThat(AuthorshipService.level(35)).isEqualTo("unclear");
        assertThat(AuthorshipService.level(65)).isEqualTo("unclear");
        assertThat(AuthorshipService.level(66)).isEqualTo("high");
    }

    // --- FA-K.10 Fragen ---

    @Test
    void answersOnlyFromStarredAndSavedArticlesWithNumberedSources() {
        enable(AiFeatures.ALL);
        Feed feed = feed("https://a.example/feed", "Agentur", null);
        Article starred = article(feed, "Vulkanausbruch auf Island", "Lava fließt ins Meer, der Flughafen ist zu.",
                Instant.now().minus(Duration.ofHours(2)));
        Article saved = article(feed, "Neuer Kernel 7.0", "Viele Treiber.", Instant.now().minus(Duration.ofHours(1)));
        Article other = article(feed, "Vulkan auf Island: Neues", "Wieder Lava.", Instant.now());
        CHAT.set(body -> AiFeaturesTest.streamed("Kein Wissen"));
        assertThat(asks.ask("Was ist mit dem Vulkan?", s -> { }, d -> { }).text()).isEqualTo(AskService.NOTHING_KEPT);
        assertThat(CHATS).isEmpty();

        articleService.star(starred.getId(), true);
        SaveFolder folder = saveFolders.create("Linux");
        articleService.setSaveFolders(saved.getId(), List.of(folder.getId()));
        embeddings.runOnce();

        CHAT.set(body -> AiFeaturesTest.streamed("Auf Island ist ein Vulkan ausgebrochen [1]."));
        List<AskService.Source> seen = new ArrayList<>();
        AskService.Answer answer = asks.ask("Was ist mit dem Feuerberg auf Island?", seen::addAll, d -> { });
        assertThat(answer.text()).isEqualTo("Auf Island ist ein Vulkan ausgebrochen [1].");
        assertThat(seen).extracting(AskService.Source::id).first().isEqualTo(starred.getId());
        assertThat(seen).extracting(AskService.Source::id).doesNotContain(other.getId());
        assertThat(seen.getFirst().number()).isEqualTo(1);
        String prompt = userPrompt(CHATS.getFirst());
        assertThat(prompt).contains("Frage: Was ist mit dem Feuerberg auf Island?", "<article nr=\"1\">",
                "Vulkanausbruch auf Island").doesNotContain("Wieder Lava");

        // Dieselbe Frage kostet nichts mehr
        assertThat(asks.ask("Was ist mit dem Feuerberg auf Island?", s -> { }, d -> { }).cached()).isTrue();
        assertThat(CHATS).hasSize(1);
        // Ohne passenden Artikel antwortet die App selbst
        assertThat(asks.ask("Ein gutes Rezept?", s -> { }, d -> { }).text()).isEqualTo(AskService.NOTHING_FOUND);
        assertThat(CHATS).hasSize(1);
    }

    // --- FA-K.11 / FA-E.2.8 KI-Bedingung ---

    private static final Pattern ARTICLE = Pattern.compile("<article nr=\"(\\d+)\">\\nTitel: ([^\\n]*)");

    /** Antwortet auf KI-Bedingungen: getroffen sind Artikel, deren Titel mit „Anzeige“ beginnt. */
    private static MockResponse sponsoredFilter(JsonNode body) {
        Matcher m = ARTICLE.matcher(userPrompt(body));
        List<Integer> hits = new ArrayList<>();
        while (m.find()) {
            if (m.group(2).startsWith("Anzeige")) {
                hits.add(Integer.parseInt(m.group(1)));
            }
        }
        return AiFeaturesTest.chatReply("{\"matches\": " + hits + "}");
    }

    private static String rss(String... titles) {
        StringBuilder items = new StringBuilder();
        for (String title : titles) {
            items.append("<item><title>").append(title).append("</title><guid>").append(title.hashCode())
                    .append("</guid><description>Text zu ").append(title).append("</description></item>");
        }
        return "<?xml version=\"1.0\"?><rss version=\"2.0\"><channel><title>Blog</title><link>https://blog.example</link>"
                + items + "</channel></rss>";
    }

    private Long hideRule(MatchMode mode, RuleDefinition.Condition... conditions) {
        return rules.create(new RuleDefinition("Werbung", null, null, null, mode, null, List.of(conditions),
                List.of(new RuleDefinition.Action(ActionType.HIDE, null, null)))).getId();
    }

    private static RuleDefinition.Condition ai(String text) {
        return new RuleDefinition.Condition(ConditionField.AI, ConditionOperator.MATCHES, text);
    }

    @Test
    void aiConditionHidesNewArticlesOnFetchWithOneRequestPerBatch() {
        enable(AiFeatures.ALL);
        String[] body = {rss("Erster Beitrag")};
        serve("/blog", () -> new MockResponse.Builder().code(200).body(body[0]).build());
        Feed feed = feedService.subscribe(url("/blog"), null);
        hideRule(MatchMode.ALL, ai("Gesponserte Beiträge"));
        CHAT.set(AiTier3Test::sponsoredFilter);

        body[0] = rss("Erster Beitrag", "Anzeige: Kaufen Sie jetzt", "Neue Treiber", "Anzeige: Rabatt");
        assertThat(refreshService.refresh(feed.getId()).newArticles()).isEqualTo(3);
        assertThat(CHATS).hasSize(1);
        JsonNode request = CHATS.getFirst();
        assertThat(request.path("model").asString()).isEqualTo("test/cheap");
        assertThat(userPrompt(request)).contains("<condition>Gesponserte Beiträge</condition>")
                .doesNotContain("Erster Beitrag");
        List<ArticleRow> visible = articleService.list(
                new ArticleQuery(feed.getId(), null, null, false, null, false, false, "newest", null, 50)).rows();
        assertThat(visible).extracting(ArticleRow::title).containsExactlyInAnyOrder("Erster Beitrag", "Neue Treiber");
    }

    @Test
    void otherConditionsDecideFirstAndFailuresKeepArticlesVisible() {
        enable(AiFeatures.ALL);
        String[] body = {rss("Start")};
        serve("/blog2", () -> new MockResponse.Builder().code(200).body(body[0]).build());
        Feed feed = feedService.subscribe(url("/blog2"), null);
        // Titel muss „Rabatt“ enthalten UND die KI-Bedingung zutreffen: nur dann wird das Modell gefragt
        hideRule(MatchMode.ALL, ai("Werbung"),
                new RuleDefinition.Condition(ConditionField.TITLE, ConditionOperator.CONTAINS, "rabatt"));
        CHAT.set(AiTier3Test::sponsoredFilter);
        body[0] = rss("Start", "Neue Treiber", "Anzeige: Rabatt");
        refreshService.refresh(feed.getId());
        assertThat(CHATS).hasSize(1);
        assertThat(userPrompt(CHATS.getFirst())).contains("Anzeige: Rabatt").doesNotContain("Neue Treiber");

        // Fällt der Anbieter aus, bleibt der Artikel sichtbar
        CHATS.clear();
        CHAT_STATUS.set(500);
        body[0] = rss("Start", "Neue Treiber", "Anzeige: Rabatt", "Anzeige: Noch mehr Rabatt");
        assertThat(refreshService.refresh(feed.getId()).newArticles()).isEqualTo(1);
        List<ArticleRow> visible = articleService.list(
                new ArticleQuery(feed.getId(), null, null, false, null, false, false, "newest", null, 50)).rows();
        assertThat(visible).extracting(ArticleRow::title).contains("Anzeige: Noch mehr Rabatt")
                .doesNotContain("Anzeige: Rabatt");
    }

    @Test
    void ruleTestChecksExistingArticlesOnceAndApplyReusesAnswers() {
        enable(AiFeatures.ALL);
        Feed feed = feed("https://a.example/feed", "A", null);
        article(feed, "Anzeige: Neues Auto", "Jetzt kaufen.", Instant.now());
        article(feed, "Neuer Kernel", "Treiber.", Instant.now());
        CHAT.set(AiTier3Test::sponsoredFilter);

        RuleTestResult result = rules.test(new RuleDefinition("Werbung", null, null, null, null, null,
                List.of(ai("Gesponserte Beiträge")), List.of(new RuleDefinition.Action(ActionType.HIDE, null, null))));
        assertThat(result.matches()).extracting(RuleTestResult.Match::title).containsExactly("Anzeige: Neues Auto");
        assertThat(result.ai().checked()).isEqualTo(2);
        assertThat(result.ai().unchecked()).isZero();
        assertThat(CHATS).hasSize(1);

        Long id = hideRule(MatchMode.ALL, ai("Gesponserte Beiträge"));
        assertThat(rules.apply(id, true)).isEqualTo(1);
        assertThat(rules.apply(id, false)).isEqualTo(1);
        assertThat(CHATS).hasSize(1);

        // Ohne eingeschaltete Funktion trifft die KI-Bedingung nie zu
        enable(new AiFeatures(true, true, true, true, true, true, true));
        RuleTestResult off = rules.test(id);
        assertThat(off.matches()).isEmpty();
        assertThat(off.ai().problem()).contains("ausgeschaltet");
    }

    // --- FA-K.9 Wichtig für dich ---

    @Test
    void learnsFromSignalsAndSortsByRelevance() {
        enable(new AiFeatures(true, false, false, false, false, false, false, true, false, false, false, false));
        Feed kernel = feed("https://k.example/feed", "Kernel-News", null);
        Feed sport = feed("https://s.example/feed", "Sport", null);
        Instant start = Instant.now().minus(Duration.ofDays(5));
        List<Long> liked = new ArrayList<>();
        List<Long> skipped = new ArrayList<>();
        for (int i = 0; i < 55; i++) {
            liked.add(article(kernel, "Kernel Version " + i, "Treiber " + i, start.plusSeconds(i)).getId());
        }
        for (int i = 0; i < 20; i++) {
            skipped.add(article(sport, "Fußball Spieltag " + i, "Tore " + i, start.plusSeconds(100 + i)).getId());
        }
        embeddings.runOnce();
        signals.record(liked.subList(0, 30), ReadingSignalType.EXPAND);
        signals.record(liked.subList(30, 55), ReadingSignalType.OPEN_ORIGINAL);
        assertThat(ranking.train().reason()).contains("Noch zu wenige überscrollte Artikel: 0 von 10");
        signals.record(skipped, ReadingSignalType.SKIPPED);

        RankingService.Status status = ranking.train();
        assertThat(status.reason()).isNull();
        assertThat(status.positives()).isEqualTo(55);
        assertThat(status.negatives()).isEqualTo(20);
        assertThat(ranking.unavailableReason()).isNull();

        // Neue Artikel bekommen ihren Score, sobald das Embedding da ist
        Article newKernel = article(sport, "Kernel 8 erscheint", "Neue Treiber", Instant.now().minus(Duration.ofHours(2)));
        Article newSport = article(kernel, "Fußball am Abend", "Ein Tor", Instant.now());
        Article noVector = article(kernel, "Noch ohne Vektor", "Text", Instant.now());
        embeddings.runOnce();
        jdbc.update("update article set rank_score = null where id = ?", noVector.getId());

        ArticlePage first = articleService.list(new ArticleQuery(null, null, null, false, null, false, false,
                "relevance", null, 40));
        assertThat(first.rows().getFirst().rankScore()).isGreaterThan(0.5);
        // Blättern mit Cursor: alle Artikel genau einmal, der ohne Score zuletzt
        List<Long> all = new ArrayList<>(first.rows().stream().map(ArticleRow::id).toList());
        String cursor = first.nextCursor();
        while (cursor != null) {
            ArticlePage next = articleService.list(new ArticleQuery(null, null, null, false, null, false, false,
                    "relevance", cursor, 40));
            next.rows().forEach(r -> all.add(r.id()));
            cursor = next.nextCursor();
        }
        assertThat(all).doesNotHaveDuplicates().hasSize(78);
        assertThat(all.getLast()).isEqualTo(noVector.getId());
        // Thema schlägt Quelle und Datum: der Kernel-Artikel im Sport-Feed vor dem neueren Fußball-Artikel
        assertThat(all.indexOf(newKernel.getId())).isLessThan(all.indexOf(newSport.getId()));
        assertThat(all.indexOf(newKernel.getId())).isLessThan(all.indexOf(skipped.getFirst()));
    }

    @Test
    void signalsAreOnlyCollectedWhileRankingIsOn() {
        enable(new AiFeatures(true, false, false, false, false, false, false));
        Article a = article(feed("https://a.example/feed", "A", null), "Titel", "Text", Instant.now());
        articleService.star(a.getId(), true);
        assertThat(signals.record(a.getId(), ReadingSignalType.EXPAND)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from reading_signal", Integer.class)).isZero();

        enable(new AiFeatures(true, false, false, false, false, false, false, true, false, false, false, false));
        articleService.star(a.getId(), false);
        articleService.star(a.getId(), true);
        assertThat(signals.record(a.getId(), ReadingSignalType.EXPAND)).isEqualTo(1);
        assertThat(signals.record(a.getId(), ReadingSignalType.EXPAND)).isZero();
        assertThat(jdbc.queryForList("select signal_type from reading_signal order by signal_type", String.class))
                .containsExactly("EXPAND", "STAR");
    }
}
