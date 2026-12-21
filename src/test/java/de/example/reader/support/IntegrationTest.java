package de.example.reader.support;

import de.example.reader.domain.Article;
import de.example.reader.domain.Feed;
import de.example.reader.domain.FeedFolder;
import de.example.reader.fetch.TextUtils;
import de.example.reader.repository.ArticleRepository;
import de.example.reader.repository.FeedFolderRepository;
import de.example.reader.repository.FeedRepository;
import jakarta.persistence.EntityManagerFactory;
import mockwebserver3.Dispatcher;
import mockwebserver3.MockResponse;
import mockwebserver3.MockWebServer;
import mockwebserver3.RecordedRequest;
import okio.Buffer;
import org.hibernate.search.mapper.orm.Search;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Basis für Integrationstests mit Spring-Kontext, In-Memory-H2, Lucene-Index im Speicher und einem
 * MockWebServer, der Feeds unter frei wählbaren Pfaden ausliefert.
 */
@SpringBootTest
@ActiveProfiles("test")
public abstract class IntegrationTest {

    protected static MockWebServer server;
    protected static final Map<String, Supplier<MockResponse>> ROUTES = new ConcurrentHashMap<>();

    @Autowired
    protected JdbcTemplate jdbc;
    @Autowired
    protected EntityManagerFactory emf;
    @Autowired
    protected FeedRepository feedRepository;
    @Autowired
    protected FeedFolderRepository feedFolderRepository;
    @Autowired
    protected ArticleRepository articleRepository;
    @Autowired
    protected PlatformTransactionManager transactionManager;

    @BeforeAll
    static void startServer() throws IOException {
        server = new MockWebServer();
        server.setDispatcher(new Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) {
                Supplier<MockResponse> route = ROUTES.get(request.getUrl().encodedPath());
                return route != null ? route.get() : new MockResponse.Builder().code(404).build();
            }
        });
        server.start();
    }

    @AfterAll
    static void stopServer() {
        server.close();
        ROUTES.clear();
    }

    @BeforeEach
    protected void cleanDatabase() {
        ROUTES.clear();
        jdbc.execute("delete from notification_log");
        jdbc.execute("delete from saved_article");
        jdbc.execute("delete from article");
        jdbc.execute("delete from rule");
        jdbc.execute("delete from feed");
        jdbc.execute("delete from feed_folder");
        jdbc.execute("delete from save_folder");
        jdbc.execute("delete from setting");
        jdbc.execute("delete from ai_result");
        jdbc.execute("delete from ai_usage");
        jdbc.execute("delete from ranking_model");
        var workspace = Search.mapping(emf).scope(Article.class).workspace();
        workspace.purge();
        workspace.refresh();
        var vectors = Search.mapping(emf).scope(de.example.reader.domain.ArticleEmbedding.class).workspace();
        vectors.purge();
        vectors.refresh();
    }

    protected String url(String path) {
        return server.url(path).toString();
    }

    protected static void serve(String path, String fixture, String contentType) {
        ROUTES.put(path, () -> {
            Buffer body = new Buffer();
            body.write(Fixtures.bytes(fixture));
            return new MockResponse.Builder().code(200).addHeader("Content-Type", contentType).body(body).build();
        });
    }

    protected static void serve(String path, Supplier<MockResponse> response) {
        ROUTES.put(path, response);
    }

    protected <T> T inTx(Supplier<T> action) {
        return new TransactionTemplate(transactionManager).execute(status -> action.get());
    }

    protected FeedFolder folder(String name) {
        return inTx(() -> feedFolderRepository.save(new FeedFolder(name, 0)));
    }

    protected Feed feed(String url, String title, FeedFolder folder) {
        return inTx(() -> {
            Feed feed = new Feed(url, Instant.now());
            feed.setTitle(title);
            feed.setFolder(folder);
            return feedRepository.save(feed);
        });
    }

    protected Article article(Feed feed, String title, String content, Instant publishedAt) {
        return inTx(() -> {
            Feed managed = feed == null ? null : feedRepository.findById(feed.getId()).orElseThrow();
            Article article = new Article(managed, title, TextUtils.sha256(title), publishedAt, Instant.now());
            article.setTitle(title);
            article.setContent(content == null ? null : "<p>" + content + "</p>");
            article.setSummary(content);
            article.setLink("https://example.org/" + Math.abs(title.hashCode()));
            return articleRepository.save(article);
        });
    }

    protected Article reload(Long id) {
        return inTx(() -> articleRepository.findAllWithFeed(java.util.List.of(id)).getFirst());
    }
}
