package de.example.reader.perf;

import de.example.reader.fetch.TextUtils;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Seed-Skript für die Performance-Messung (Abschnitt 7): legt bei leerer Datenbank 200 Abos in
 * 10 Feed-Ordnern und 100.000 Artikel an. Aktiv nur im Profil {@code perf}. Der Suchindex wird
 * danach vom {@link de.example.reader.search.IndexInitializer} im Hintergrund aufgebaut.
 *
 * <p>Die Daten werden per JDBC-Batch geschrieben, weil das um ein Vielfaches schneller ist als
 * über JPA. Die Sequenzen werden anschließend hinter die höchste ID gesetzt.
 */
@Component
@Profile("perf")
@Order(0)
public class PerfDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(PerfDataSeeder.class);
    private static final int BATCH = 1000;

    private static final String[] WORDS = {
            "Linux", "Kernel", "Datenbank", "Sicherheit", "Browser", "Update", "Server", "Netzwerk",
            "Programmierung", "Java", "Spring", "Cloud", "Speicher", "Prozessor", "Grafikkarte", "Smartphone",
            "Regierung", "Bundestag", "Wahl", "Wirtschaft", "Energie", "Klima", "Forschung", "Raumfahrt",
            "Fußball", "Bahn", "Verkehr", "Gesundheit", "Bildung", "Schule", "Universität", "Kultur",
            "neue", "schnelle", "sichere", "offene", "kostenlose", "große", "kleine", "wichtige",
            "Version", "Fehler", "Lücke", "Studie", "Bericht", "Analyse", "Test", "Vergleich",
            "veröffentlicht", "angekündigt", "verbessert", "entdeckt", "geschlossen", "geplant", "gestartet",
            "und", "mit", "für", "über", "nach", "bei", "gegen", "ohne", "zwischen", "durch"};

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final int feedCount;
    private final int articleCount;
    private final int folderCount;

    public PerfDataSeeder(JdbcTemplate jdbc, TransactionTemplate tx, Clock clock,
                          @Value("${reader.perf.feeds:200}") int feedCount,
                          @Value("${reader.perf.articles:100000}") int articleCount,
                          @Value("${reader.perf.folders:10}") int folderCount) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.clock = clock;
        this.feedCount = feedCount;
        this.articleCount = articleCount;
        this.folderCount = folderCount;
    }

    @Override
    public void run(ApplicationArguments args) {
        Long existing = jdbc.queryForObject("select count(*) from article", Long.class);
        if (existing != null && existing > 0) {
            log.info("Perf-Daten: Datenbank enthält bereits {} Artikel, nichts zu tun", existing);
            return;
        }
        long start = System.nanoTime();
        Random random = new Random(42);
        Instant now = clock.instant();

        tx.executeWithoutResult(status -> {
            for (int f = 1; f <= folderCount; f++) {
                jdbc.update("insert into feed_folder (id, name, position) values (?, ?, ?)", f, "Ordner " + f, f);
            }
            List<Object[]> feeds = new ArrayList<>();
            for (int i = 1; i <= feedCount; i++) {
                Long folder = i % 4 == 0 ? null : (long) (i % folderCount + 1);
                feeds.add(new Object[]{i, "https://perf.example.invalid/feed/" + i + ".xml",
                        "https://perf.example.invalid/" + i, "Testfeed " + i, folder, i,
                        Timestamp.from(now), Timestamp.from(now)});
            }
            jdbc.batchUpdate("""
                    insert into feed (id, feed_url, site_url, title, folder_id, position, last_success_at, created_at)
                    values (?, ?, ?, ?, ?, ?, ?, ?)""", feeds);
        });

        String sql = """
                insert into article (id, feed_id, feed_title_snapshot, guid, guid_hash, link, title, author, summary,
                                     content, published_at, fetched_at, read, read_at, starred, starred_at)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""";
        Duration span = Duration.ofDays(365);
        for (int from = 1; from <= articleCount; from += BATCH) {
            int to = Math.min(articleCount, from + BATCH - 1);
            int first = from;
            tx.executeWithoutResult(status -> jdbc.batchUpdate(sql, new org.springframework.jdbc.core.BatchPreparedStatementSetter() {
                @Override
                public void setValues(PreparedStatement ps, int index) throws SQLException {
                    long id = first + index;
                    int feed = (int) (id % feedCount) + 1;
                    Instant published = now.minusSeconds((long) (random.nextDouble() * span.toSeconds()));
                    boolean read = random.nextInt(100) < 70;
                    boolean starred = random.nextInt(100) < 2;
                    String title = sentence(random, 6 + random.nextInt(6));
                    String text = sentence(random, 60 + random.nextInt(120));
                    String guid = "https://perf.example.invalid/" + feed + "/artikel/" + id;
                    ps.setLong(1, id);
                    ps.setLong(2, feed);
                    ps.setString(3, "Testfeed " + feed);
                    ps.setString(4, guid);
                    ps.setString(5, TextUtils.sha256(guid));
                    ps.setString(6, guid);
                    ps.setString(7, title);
                    ps.setString(8, random.nextBoolean() ? "Redaktion" : null);
                    ps.setString(9, TextUtils.truncateAtWord(text, 300));
                    ps.setString(10, "<p>" + text + "</p><p>" + sentence(random, 40) + "</p>");
                    ps.setTimestamp(11, Timestamp.from(published));
                    ps.setTimestamp(12, Timestamp.from(published));
                    ps.setBoolean(13, read);
                    ps.setTimestamp(14, read ? Timestamp.from(now) : null);
                    ps.setBoolean(15, starred);
                    ps.setTimestamp(16, starred ? Timestamp.from(now) : null);
                }

                @Override
                public int getBatchSize() {
                    return to - first + 1;
                }
            }));
        }

        // Sequenzen hinter die vergebenen IDs setzen, damit Hibernate keine Kollisionen erzeugt
        restart("feed_folder_seq", folderCount);
        restart("feed_seq", feedCount);
        restart("article_seq", articleCount);
        log.info("Perf-Daten angelegt: {} Ordner, {} Abos, {} Artikel in {} s", folderCount, feedCount, articleCount,
                Duration.ofNanos(System.nanoTime() - start).toSeconds());
    }

    private void restart(String sequence, long maxId) {
        jdbc.execute("alter sequence " + sequence + " restart with " + (maxId + 100));
    }

    private static String sentence(Random random, int words) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < words; i++) {
            if (i > 0) {
                sb.append(' ');
            }
            sb.append(WORDS[random.nextInt(WORDS.length)]);
        }
        return sb.append('.').toString();
    }
}
