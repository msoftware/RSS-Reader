package de.example.reader.perf;

import static org.assertj.core.api.Assertions.assertThat;

import de.example.reader.search.IndexInitializer;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/**
 * Messung der Antwortzeiten aus Abschnitt 7 mit 200 Abos und 100.000 Artikeln (Seed-Skript im
 * Profil {@code perf}). Läuft nicht im normalen Build, sondern mit {@code ./mvnw -Pperf verify}.
 * Die Daten liegen unter {@code target/perf-data} und werden bei späteren Läufen wiederverwendet.
 */
@Tag("perf")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "reader.data-dir=./target/perf-data",
        "spring.datasource.url=jdbc:h2:file:./target/perf-data/reader;DB_CLOSE_ON_EXIT=FALSE",
        "spring.jpa.properties.hibernate.search.backend.directory.type=local-filesystem",
        "spring.jpa.properties.hibernate.search.backend.directory.root=./target/perf-data/index",
        "spring.jpa.properties.hibernate.search.indexing.plan.synchronization.strategy=read-sync"
})
@ActiveProfiles({"test", "perf"})
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PerformanceTest {

    private static final int RUNS = 100;

    @LocalServerPort
    int port;

    @Autowired
    IndexInitializer indexInitializer;

    @Autowired
    JdbcTemplate jdbc;

    private final HttpClient client = HttpClient.newHttpClient();

    @BeforeAll
    void waitForIndex() throws InterruptedException {
        long deadline = System.nanoTime() + Duration.ofMinutes(15).toNanos();
        while (indexInitializer.isIndexing() && System.nanoTime() < deadline) {
            Thread.sleep(1000);
        }
        assertThat(indexInitializer.isIndexing()).as("Suchindex nach 15 Minuten nicht fertig").isFalse();
        assertThat(jdbc.queryForObject("select count(*) from article", Long.class)).isGreaterThanOrEqualTo(100_000L);
        // Scores für „Wichtig für dich“ (FA-K.9), wie nach einem Training; ein Teil ohne Score
        jdbc.update("update article set rank_score = case when mod(id, 10) = 0 then null else rand() end "
                + "where rank_score is null");
        // Aufwärmen: JIT, Verbindungs-Pool und je Abfrageform die Indexseiten der Datenbank. Gemessen wird
        // der laufende Betrieb, nicht der allererste Aufruf nach dem Start.
        for (int i = 0; i < 20; i++) {
            get("/api/articles?size=50");
            get("/api/articles?size=50&unreadOnly=false");
            get("/api/articles?size=50&sort=oldest");
            get("/api/articles?size=50&sort=relevance");
            get("/api/articles?size=50&feedId=" + (i + 1));
            get("/api/articles?size=50&feedFolderId=" + (i % 10 + 1));
            get("/api/articles?size=50&starred=true");
            get("/api/subscriptions");
            get("/api/search?q=Linux");
        }
    }

    @Test
    void articleListUnder300ms() {
        Random random = new Random(1);
        List<Supplier<String>> urls = List.of(
                () -> "/api/articles?size=50",
                () -> "/api/articles?size=50&unreadOnly=false",
                () -> "/api/articles?size=50&sort=oldest",
                () -> "/api/articles?size=50&sort=relevance",
                () -> "/api/articles?size=50&unreadOnly=false&sort=relevance",
                () -> "/api/articles?size=50&sort=relevance&feedFolderId=" + (1 + random.nextInt(10)),
                () -> "/api/articles?size=50&feedId=" + (1 + random.nextInt(200)),
                () -> "/api/articles?size=50&feedFolderId=" + (1 + random.nextInt(10)),
                () -> "/api/articles?size=50&starred=true",
                () -> "/api/subscriptions");
        List<Long> times = new ArrayList<>();
        for (int i = 0; i < RUNS; i++) {
            times.add(measure(() -> get(urls.get(random.nextInt(urls.size())).get())));
        }
        report("GET /api/articles (50 Einträge)", times);
        assertThat(p95(times)).isLessThan(300);
    }

    @Test
    void searchUnder500ms() {
        Random random = new Random(2);
        String[] queries = {"Linux", "Sicherheit Lücke", "\"neue Version\"", "Datenbank", "Prozess*", "Klima Energie",
                "Universität", "Fehler", "Raumfahrt gestartet", "Bundestag Wahl"};
        List<Long> times = new ArrayList<>();
        for (int i = 0; i < RUNS; i++) {
            String q = java.net.URLEncoder.encode(queries[random.nextInt(queries.length)], java.nio.charset.StandardCharsets.UTF_8);
            String sort = random.nextBoolean() ? "relevance" : "newest";
            times.add(measure(() -> get("/api/search?size=50&sort=" + sort + "&q=" + q)));
        }
        report("GET /api/search", times);
        assertThat(p95(times)).isLessThan(500);
    }

    @Test
    void markReadUnder100ms() {
        List<Long> ids = jdbc.queryForList("select id from article order by id limit 5000", Long.class);
        List<Long> times = new ArrayList<>();
        for (int i = 0; i < RUNS / 2; i++) {
            List<Long> batch = ids.subList(i * 50, i * 50 + 50);
            boolean read = i % 2 == 0;
            String body = "{\"ids\":" + batch + ",\"read\":" + read + "}";
            times.add(measure(() -> post("/api/articles/mark-read", body)));
        }
        report("POST /api/articles/mark-read (50 IDs)", times);
        assertThat(p95(times)).isLessThan(100);
    }

    private long measure(Runnable action) {
        long start = System.nanoTime();
        action.run();
        return Duration.ofNanos(System.nanoTime() - start).toMillis();
    }

    private void get(String path) {
        send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).GET().build());
    }

    private void post(String path, String json) {
        send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json)).build());
    }

    private void send(HttpRequest request) {
        try {
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            assertThat(response.statusCode()).as(request.uri() + ": " + response.body()).isEqualTo(200);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static long p95(List<Long> times) {
        List<Long> sorted = new ArrayList<>(times);
        Collections.sort(sorted);
        return sorted.get((int) Math.ceil(sorted.size() * 0.95) - 1);
    }

    private static void report(String name, List<Long> times) {
        List<Long> sorted = times.stream().sorted().collect(Collectors.toList());
        System.out.printf("PERF %-40s n=%d median=%d ms p95=%d ms max=%d ms%n", name, sorted.size(),
                sorted.get(sorted.size() / 2), p95(sorted), sorted.getLast());
    }
}
