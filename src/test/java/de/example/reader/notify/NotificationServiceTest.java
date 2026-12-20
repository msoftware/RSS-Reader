package de.example.reader.notify;

import de.example.reader.domain.ActionType;
import de.example.reader.domain.Article;
import de.example.reader.domain.Feed;
import de.example.reader.domain.NotificationStatus;
import de.example.reader.domain.Rule;
import de.example.reader.rules.RuleDefinition;
import de.example.reader.rules.RuleService;
import de.example.reader.service.ApiException;
import de.example.reader.service.FeedRefreshService;
import de.example.reader.service.FeedService;
import de.example.reader.support.Fixtures;
import de.example.reader.support.IntegrationTest;
import de.example.reader.web.dto.NotificationSettingsDto;
import mockwebserver3.Dispatcher;
import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.RecordedRequest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Base64;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class NotificationServiceTest extends IntegrationTest {

    private static MockWebServer ntfy;
    private static final Queue<Integer> STATUS = new ConcurrentLinkedQueue<>();

    @Autowired
    NotificationService notifications;
    @Autowired
    NotificationSettingsService settingsService;
    @Autowired
    RuleService ruleService;
    @Autowired
    FeedService feedService;
    @Autowired
    FeedRefreshService refreshService;

    @BeforeAll
    static void startNtfy() throws IOException {
        ntfy = new MockWebServer();
        ntfy.setDispatcher(new Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) {
                Integer code = STATUS.poll();
                return new MockResponse.Builder().code(code == null ? 200 : code)
                        .body(code == null || code < 300 ? "{\"id\":\"abc\"}" : "{\"error\":\"kaputt\"}").build();
            }
        });
        ntfy.start();
    }

    @AfterAll
    static void stopNtfy() {
        ntfy.close();
    }

    @BeforeEach
    void drain() throws InterruptedException {
        STATUS.clear();
        while (ntfy.takeRequest(10, TimeUnit.MILLISECONDS) != null) {
            // Anfragen aus vorherigen Tests verwerfen
        }
    }

    private NotificationSettings configure(String token, String username, String password, boolean quiet,
                                           LocalTime start, LocalTime end) {
        return settingsService.update(new NotificationSettingsUpdate(ntfy.url("/").toString(), "reader-test",
                token, username, password, 3, "http://localhost:8080/", "original", quiet,
                start == null ? null : start.toString(), end == null ? null : end.toString()));
    }

    private Rule notifyRule(String name, Integer priority) {
        return ruleService.create(new RuleDefinition(name, null, null, null, null, null, List.of(),
                List.of(new RuleDefinition.Action(ActionType.NOTIFY, null, priority))));
    }

    private static String decode(String header) {
        if (header != null && header.startsWith("=?UTF-8?B?") && header.endsWith("?=")) {
            return new String(Base64.getDecoder().decode(header.substring(10, header.length() - 2)),
                    StandardCharsets.UTF_8);
        }
        return header;
    }

    private RecordedRequest next() throws InterruptedException {
        return ntfy.takeRequest(5, TimeUnit.SECONDS);
    }

    private List<NotificationStatus> statuses() {
        return jdbc.queryForList("select status from notification_log order by id", String.class).stream()
                .map(NotificationStatus::valueOf).toList();
    }

    @Test
    void sendsArticleWithHeadersAndBearerToken() throws Exception {
        configure("tk_geheim", null, null, false, null, null);
        Feed feed = feed("https://a.example/feed", "Technik", null);
        Article article = article(feed, "Häuser aus dem Drucker", "x".repeat(300), Instant.now());
        Rule rule = notifyRule("Release, wichtig", 4);

        notifications.deliver(new NotificationRequest(article.getId(), rule.getId(), 4));

        RecordedRequest request = next();
        assertThat(request.getUrl().encodedPath()).isEqualTo("/reader-test");
        assertThat(request.getHeaders().get("Title")).startsWith("=?UTF-8?B?");
        assertThat(decode(request.getHeaders().get("Title"))).isEqualTo("Technik: Häuser aus dem Drucker");
        assertThat(request.getHeaders().get("Priority")).isEqualTo("4");
        assertThat(request.getHeaders().get("Tags")).isEqualTo("Release  wichtig");
        assertThat(request.getHeaders().get("Click")).isEqualTo(article.getLink());
        assertThat(request.getHeaders().get("Authorization")).isEqualTo("Bearer tk_geheim");
        String body = request.getBody().utf8();
        assertThat(body).hasSize(200).endsWith("…");
        assertThat(statuses()).containsExactly(NotificationStatus.SENT);
    }

    @Test
    void usesBasicAuthAndAppLinkWhenConfigured() throws Exception {
        settingsService.update(new NotificationSettingsUpdate(ntfy.url("/").toString(), "reader-test", null,
                "ich", "pässwort", 2, "http://localhost:8080", "app", false, null, null));
        Feed feed = feed("https://a.example/feed", "Technik", null);
        Article article = article(feed, "Titel", "Text", Instant.now());

        notifications.deliver(new NotificationRequest(article.getId(), null, null));

        RecordedRequest request = next();
        String expected = Base64.getEncoder().encodeToString("ich:pässwort".getBytes(StandardCharsets.UTF_8));
        assertThat(request.getHeaders().get("Authorization")).isEqualTo("Basic " + expected);
        assertThat(request.getHeaders().get("Priority")).isEqualTo("2");
        assertThat(request.getHeaders().get("Click")).isEqualTo("http://localhost:8080/article/" + article.getId());
        assertThat(request.getHeaders().get("Tags")).isNull();
    }

    @Test
    void storesSecretsEncryptedAndNeverReturnsThem() {
        configure("tk_geheim", "ich", "pw", false, null, null);
        String stored = jdbc.queryForObject("select setting_value from setting where setting_key = 'ntfy.token'",
                String.class);
        assertThat(stored).startsWith("v1:").doesNotContain("tk_geheim");
        NotificationSettingsDto dto = NotificationSettingsDto.of(settingsService.get());
        assertThat(dto.hasToken()).isTrue();
        assertThat(dto.hasPassword()).isTrue();
        assertThat(dto.toString()).doesNotContain("tk_geheim");

        // null = unverändert, leer = entfernen
        configure(null, "ich", "", false, null, null);
        NotificationSettings settings = settingsService.get();
        assertThat(settings.token()).isEqualTo("tk_geheim");
        assertThat(settings.password()).isNull();
        assertThat(settings.appUrl()).isEqualTo("http://localhost:8080");

        assertThatThrownBy(() -> settingsService.update(new NotificationSettingsUpdate(null, "kein topic!", null,
                null, null, null, null, null, null, null, null))).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> settingsService.update(new NotificationSettingsUpdate("ftp://x", "t", null,
                null, null, null, null, null, null, null, null))).hasMessageContaining("Server-URL");
        assertThatThrownBy(() -> settingsService.update(new NotificationSettingsUpdate(null, "t", null,
                null, null, null, null, null, true, "25:00", null))).hasMessageContaining("Uhrzeit");
    }

    @Test
    void throttlesTenPerRuleAndHourThenSendsSummary() throws Exception {
        configure(null, null, null, false, null, null);
        Feed feed = feed("https://a.example/feed", "Technik", null);
        Rule rule = notifyRule("Viel", null);
        for (int i = 0; i < 12; i++) {
            Article article = article(feed, "Artikel " + i, "Text", Instant.now());
            notifications.deliver(new NotificationRequest(article.getId(), rule.getId(), null));
        }
        for (int i = 0; i < 10; i++) {
            assertThat(next()).isNotNull();
        }
        assertThat(statuses()).filteredOn(s -> s == NotificationStatus.THROTTLED).hasSize(2);

        notifications.flush(); // noch gedrosselt
        assertThat(ntfy.takeRequest(200, TimeUnit.MILLISECONDS)).isNull();

        jdbc.update("update notification_log set created_at = dateadd('HOUR', -2, created_at) where status = 'SENT'");
        notifications.flush();
        RecordedRequest summary = next();
        assertThat(decode(summary.getHeaders().get("Title"))).isEqualTo("2 weitere Artikel für „Viel“");
        assertThat(summary.getHeaders().get("Click")).isEqualTo("http://localhost:8080/");
        assertThat(statuses()).filteredOn(s -> s == NotificationStatus.SUMMARIZED).hasSize(2);
        assertThat(statuses()).doesNotContain(NotificationStatus.THROTTLED);
    }

    @Test
    void retriesServerErrorsButNotClientErrors() throws Exception {
        configure(null, null, null, false, null, null);
        Feed feed = feed("https://a.example/feed", "Technik", null);
        Article article = article(feed, "Titel", "Text", Instant.now());
        STATUS.add(500);
        STATUS.add(503);
        notifications.deliver(new NotificationRequest(article.getId(), null, null));
        assertThat(ntfy.getRequestCount()).isGreaterThanOrEqualTo(3);
        assertThat(statuses()).containsExactly(NotificationStatus.SENT);

        int before = ntfy.getRequestCount();
        STATUS.add(403);
        notifications.deliver(new NotificationRequest(article.getId(), null, null));
        assertThat(ntfy.getRequestCount()).isEqualTo(before + 1);
        assertThat(statuses()).containsExactly(NotificationStatus.SENT, NotificationStatus.FAILED);
        String error = jdbc.queryForObject("select error from notification_log where status = 'FAILED'", String.class);
        assertThat(error).contains("403").contains("kaputt");
    }

    @Test
    void holdsBackDuringQuietHoursExceptPriorityFive() throws Exception {
        LocalTime now = LocalTime.now(ZoneId.systemDefault()).withSecond(0).withNano(0);
        configure(null, null, null, true, now.minusHours(1), now.plusHours(1));
        Feed feed = feed("https://a.example/feed", "Technik", null);
        Rule rule = notifyRule("Nachts", null);
        Article quiet = article(feed, "Leise", "Text", Instant.now());
        Article urgent = article(feed, "Dringend", "Text", Instant.now());

        notifications.deliver(new NotificationRequest(quiet.getId(), rule.getId(), 3));
        notifications.deliver(new NotificationRequest(urgent.getId(), rule.getId(), 5));
        assertThat(decode(next().getHeaders().get("Title"))).isEqualTo("Technik: Dringend");
        assertThat(ntfy.takeRequest(200, TimeUnit.MILLISECONDS)).isNull();

        notifications.flush(); // Ruhezeit läuft noch
        assertThat(ntfy.takeRequest(200, TimeUnit.MILLISECONDS)).isNull();

        configure(null, null, null, false, null, null);
        notifications.flush();
        RecordedRequest summary = next();
        assertThat(decode(summary.getHeaders().get("Title"))).isEqualTo("1 neuer Artikel während der Ruhezeit");
        assertThat(summary.getBody().utf8()).isEqualTo("Nachts: 1");
    }

    @Test
    void notifiesAfterCommitForNewArticlesOnRefreshOnly() throws Exception {
        configure(null, null, null, false, null, null);
        notifyRule("Alles", null);
        String original = Fixtures.text("rss20.xml");
        String[] body = {original};
        serve("/feed", () -> new MockResponse.Builder().code(200).body(body[0]).build());
        Feed feed = feedService.subscribe(url("/feed"), null);
        assertThat(ntfy.takeRequest(300, TimeUnit.MILLISECONDS)).isNull();

        body[0] = original.replaceFirst("<item>", """
                <item>
                  <title>Ganz neu</title>
                  <link>https://blog.example.org/neu</link>
                  <guid>neu-1</guid>
                  <description>Frisch eingetroffen</description>
                </item>
                <item>""".stripIndent());
        assertThat(refreshService.refresh(feed.getId()).newArticles()).isEqualTo(1);
        RecordedRequest request = next();
        assertThat(request).isNotNull();
        assertThat(decode(request.getHeaders().get("Title"))).isEqualTo("Technik Blog: Ganz neu");
        assertThat(request.getBody().utf8()).isEqualTo("Frisch eingetroffen");
    }

    @Test
    void testMessageShowsServerResponse() {
        assertThatThrownBy(() -> notifications.sendTest()).hasMessageContaining("Topic");
        configure(null, null, null, false, null, null);
        NotificationService.TestResult ok = notifications.sendTest();
        assertThat(ok.ok()).isTrue();
        assertThat(ok.status()).isEqualTo(200);
        assertThat(ok.response()).contains("abc");

        STATUS.add(401);
        NotificationService.TestResult denied = notifications.sendTest();
        assertThat(denied.ok()).isFalse();
        assertThat(denied.status()).isEqualTo(401);
    }
}
