package de.example.reader.web;

import de.example.reader.domain.Article;
import de.example.reader.domain.Feed;
import de.example.reader.domain.FeedFolder;
import de.example.reader.support.Fixtures;
import de.example.reader.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class ApiTest extends IntegrationTest {

    private static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");

    @Autowired
    MockMvc mvc;

    private String json(String body) {
        return body.replace('\'', '"');
    }

    // --- Abos ------------------------------------------------------------------------------------

    @Test
    void createsFeedAndListsSubscriptions() throws Exception {
        serve("/rss.xml", "rss20.xml", "application/rss+xml");
        FeedFolder folder = folder("Technik");
        mvc.perform(post("/api/feeds").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'url':'" + url("/rss.xml") + "','folderId':" + folder.getId() + "}")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Technik Blog"))
                .andExpect(jsonPath("$.unreadCount").value(2))
                .andExpect(jsonPath("$.folderId").value(folder.getId()));

        mvc.perform(get("/api/subscriptions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalUnread").value(2))
                .andExpect(jsonPath("$.folders[0].name").value("Technik"))
                .andExpect(jsonPath("$.folders[0].unreadCount").value(2))
                .andExpect(jsonPath("$.folders[0].feeds[0].title").value("Technik Blog"))
                .andExpect(jsonPath("$.feeds", hasSize(0)));

        mvc.perform(get("/api/counts"))
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.folders['" + folder.getId() + "']").value(2));
    }

    @Test
    void feedErrorsAreProblemDetails() throws Exception {
        serve("/rss.xml", "rss20.xml", "application/rss+xml");
        serve("/two", "page-two-feeds.html", "text/html");
        mvc.perform(post("/api/feeds").contentType(MediaType.APPLICATION_JSON).content(json("{'url':''}")))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Bitte eine Adresse angeben."));
        mvc.perform(post("/api/feeds").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'url':'" + url("/two") + "'}")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.candidates", hasSize(2)))
                .andExpect(jsonPath("$.candidates[0].title").value("RSS"));
        mvc.perform(post("/api/feeds").contentType(MediaType.APPLICATION_JSON)
                .content(json("{'url':'" + url("/rss.xml") + "'}"))).andExpect(status().isCreated());
        mvc.perform(post("/api/feeds").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'url':'" + url("/rss.xml") + "'}")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Dieser Feed ist bereits abonniert"));
        mvc.perform(post("/api/feeds").contentType(MediaType.APPLICATION_JSON).content("kaputt"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Ungültige Anfrage."));
        mvc.perform(get("/api/feeds/999")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Abo nicht gefunden."));
        mvc.perform(get("/api/feeds/abc")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/does-not-exist")).andExpect(status().isNotFound());
    }

    @Test
    void updatesRefreshesReordersAndDeletesFeeds() throws Exception {
        serve("/rss.xml", "rss20.xml", "application/rss+xml");
        Feed feed = feed(url("/rss.xml"), "Alt", null);
        Feed other = feed("https://other.example.org/rss", "Anderes", null);
        FeedFolder folder = folder("Ordner");

        mvc.perform(patch("/api/feeds/" + feed.getId()).contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'customTitle':'Neu','folderId':" + folder.getId() + "}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Neu"))
                .andExpect(jsonPath("$.folderId").value(folder.getId()));
        mvc.perform(patch("/api/feeds/" + feed.getId()).contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'folderId':null}")))
                .andExpect(jsonPath("$.folderId").doesNotExist());

        mvc.perform(post("/api/feeds/" + feed.getId() + "/refresh"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OK"))
                .andExpect(jsonPath("$.newArticles").value(2))
                .andExpect(jsonPath("$.feed.unreadCount").value(2));
        mvc.perform(post("/api/feeds/refresh")).andExpect(status().isAccepted());
        mvc.perform(put("/api/feeds/order").contentType(MediaType.APPLICATION_JSON)
                .content(json("{'ids':[" + other.getId() + "," + feed.getId() + "]}"))).andExpect(status().isNoContent());
        mvc.perform(get("/api/feeds/" + other.getId())).andExpect(jsonPath("$.position").value(0));

        mvc.perform(delete("/api/feeds/" + feed.getId())).andExpect(status().isNoContent());
        mvc.perform(delete("/api/feeds/" + feed.getId())).andExpect(status().isNotFound());
    }

    // --- Feed-Ordner -----------------------------------------------------------------------------

    @Test
    void managesFeedFolders() throws Exception {
        MvcResult created = mvc.perform(post("/api/feed-folders").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'name':'Technik'}")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Technik"))
                .andReturn();
        long id = Long.parseLong(created.getResponse().getContentAsString().replaceAll(".*\"id\":(\\d+).*", "$1"));
        mvc.perform(post("/api/feed-folders").contentType(MediaType.APPLICATION_JSON).content(json("{'name':'Technik'}")))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/feed-folders").contentType(MediaType.APPLICATION_JSON).content(json("{'name':''}")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Bitte einen Namen angeben."));
        mvc.perform(patch("/api/feed-folders/" + id).contentType(MediaType.APPLICATION_JSON)
                .content(json("{'name':'IT'}"))).andExpect(jsonPath("$.name").value("IT"));
        mvc.perform(get("/api/feed-folders")).andExpect(jsonPath("$[0].name").value("IT"));
        mvc.perform(get("/api/feed-folders/" + id)).andExpect(jsonPath("$.name").value("IT"));
        mvc.perform(put("/api/feed-folders/order").contentType(MediaType.APPLICATION_JSON)
                .content(json("{'ids':[" + id + "]}"))).andExpect(status().isNoContent());
        mvc.perform(delete("/api/feed-folders/" + id)).andExpect(status().isNoContent());
        mvc.perform(delete("/api/feed-folders/" + id)).andExpect(status().isNotFound());
    }

    // --- Artikel ---------------------------------------------------------------------------------

    @Test
    void listsAndReadsArticles() throws Exception {
        Feed feed = feed("https://a.example.org/rss", "A", null);
        Article a1 = article(feed, "eins", "Inhalt eins", T0);
        Article a2 = article(feed, "zwei", "Inhalt zwei", T0.plusSeconds(60));

        MvcResult page = mvc.perform(get("/api/articles").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].id").value(a2.getId()))
                .andExpect(jsonPath("$.items[0].feedTitle").value("A"))
                .andExpect(jsonPath("$.items[0].content").doesNotExist())
                .andExpect(jsonPath("$.nextCursor").isString())
                .andReturn();
        String cursor = page.getResponse().getContentAsString().replaceAll(".*\"nextCursor\":\"([^\"]+)\".*", "$1");
        mvc.perform(get("/api/articles").param("size", "1").param("cursor", cursor))
                .andExpect(jsonPath("$.items[0].id").value(a1.getId()))
                .andExpect(jsonPath("$.nextCursor").doesNotExist());
        mvc.perform(get("/api/articles").param("feedId", feed.getId().toString()).param("sort", "oldest"))
                .andExpect(jsonPath("$.items[0].id").value(a1.getId()));
        mvc.perform(get("/api/articles").param("sort", "x")).andExpect(status().isBadRequest());

        mvc.perform(get("/api/articles/" + a1.getId()))
                .andExpect(jsonPath("$.content").value("<p>Inhalt eins</p>"))
                .andExpect(jsonPath("$.saveFolderIds", hasSize(0)));
        mvc.perform(get("/api/articles/999")).andExpect(status().isNotFound());
    }

    @Test
    void marksArticlesRead() throws Exception {
        Feed feed = feed("https://a.example.org/rss", "A", null);
        Article a1 = article(feed, "eins", "x", T0);
        Article a2 = article(feed, "zwei", "x", T0);

        mvc.perform(post("/api/articles/mark-read").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'ids':[" + a1.getId() + "],'read':true}")))
                .andExpect(jsonPath("$.updated").value(1));
        // sendBeacon schickt Text
        mvc.perform(post("/api/articles/mark-read").contentType(MediaType.TEXT_PLAIN)
                        .content(json("{'ids':[" + a2.getId() + "]}")))
                .andExpect(jsonPath("$.updated").value(1));
        mvc.perform(post("/api/articles/mark-read").contentType(MediaType.TEXT_PLAIN).content("kein json"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/articles/mark-read").contentType(MediaType.TEXT_PLAIN).content("{}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/articles/mark-read").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'ids':[" + a1.getId() + "],'read':false}")))
                .andExpect(jsonPath("$.updated").value(1));
        mvc.perform(post("/api/articles/mark-read").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("ids fehlt."));

        mvc.perform(post("/api/articles/mark-all-read").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'feedId':" + feed.getId() + ",'before':'" + Instant.now().plusSeconds(5) + "'}")))
                .andExpect(jsonPath("$.updated").value(1));
        mvc.perform(post("/api/articles/mark-all-read").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void starsAndSavesArticles() throws Exception {
        Feed feed = feed("https://a.example.org/rss", "A", null);
        Article a = article(feed, "eins", "x", T0);

        mvc.perform(put("/api/articles/" + a.getId() + "/star"))
                .andExpect(jsonPath("$.starred").value(true))
                .andExpect(jsonPath("$.starredAt").isString());
        mvc.perform(get("/api/articles").param("starred", "true")).andExpect(jsonPath("$.items", hasSize(1)));
        mvc.perform(delete("/api/articles/" + a.getId() + "/star")).andExpect(jsonPath("$.starred").value(false));
        mvc.perform(put("/api/articles/999/star")).andExpect(status().isNotFound());

        MvcResult created = mvc.perform(post("/api/save-folders").contentType(MediaType.APPLICATION_JSON)
                .content(json("{'name':'Später'}"))).andExpect(status().isCreated()).andReturn();
        long folderId = Long.parseLong(created.getResponse().getContentAsString().replaceAll(".*\"id\":(\\d+).*", "$1"));
        mvc.perform(put("/api/articles/" + a.getId() + "/save-folders").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'folderIds':[" + folderId + "]}")))
                .andExpect(jsonPath("$.saveFolderIds[0]").value(folderId));
        mvc.perform(get("/api/articles").param("saveFolderId", String.valueOf(folderId)))
                .andExpect(jsonPath("$.items[0].id").value(a.getId()))
                .andExpect(jsonPath("$.items[0].saveFolderIds[0]").value(folderId));
        mvc.perform(get("/api/save-folders")).andExpect(jsonPath("$[0].articleCount").value(1));
        mvc.perform(get("/api/save-folders/" + folderId)).andExpect(jsonPath("$.name").value("Später"));
        mvc.perform(patch("/api/save-folders/" + folderId).contentType(MediaType.APPLICATION_JSON)
                .content(json("{'name':'Lesen'}"))).andExpect(jsonPath("$.name").value("Lesen"));
        mvc.perform(post("/api/save-folders").contentType(MediaType.APPLICATION_JSON)
                .content(json("{'name':'lesen'}"))).andExpect(status().isConflict());
        mvc.perform(put("/api/articles/" + a.getId() + "/save-folders").contentType(MediaType.APPLICATION_JSON)
                .content(json("{'folderIds':[12345]}"))).andExpect(status().isNotFound());
        mvc.perform(delete("/api/save-folders/" + folderId + "/articles/" + a.getId())).andExpect(status().isNoContent());
        mvc.perform(delete("/api/save-folders/" + folderId + "/articles/" + a.getId())).andExpect(status().isNotFound());
        mvc.perform(delete("/api/save-folders/" + folderId)).andExpect(status().isNoContent());
        mvc.perform(get("/api/save-folders/" + folderId)).andExpect(status().isNotFound());
    }

    // --- Suche, OPML, Einstellungen -------------------------------------------------------------

    @Test
    void searchesArticles() throws Exception {
        Feed feed = feed("https://a.example.org/rss", "A", null);
        article(feed, "Häuser im Test", "Gedruckte Häuser", T0);
        mvc.perform(get("/api/search").param("q", "Haeuser"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].titleHighlight").value("<mark>Häuser</mark> im Test"))
                .andExpect(jsonPath("$.hasMore").value(false));
        mvc.perform(get("/api/search").param("q", "\"((")).andExpect(status().isOk());
        mvc.perform(get("/api/search")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Bitte einen Suchbegriff eingeben."));
    }

    @Test
    void importsAndExportsOpml() throws Exception {
        mvc.perform(multipart("/api/opml/import").file(new MockMultipartFile("file", "abos.opml", "text/x-opml",
                        Fixtures.bytes("feedly.opml"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.created").value(4))
                .andExpect(jsonPath("$.skipped", hasSize(1)))
                .andExpect(jsonPath("$.failed", hasSize(1)));
        mvc.perform(multipart("/api/opml/import").file(new MockMultipartFile("file", "bild.png", "image/png",
                new byte[]{1}))).andExpect(status().isBadRequest());
        mvc.perform(multipart("/api/opml/import")).andExpect(status().isBadRequest());

        mvc.perform(get("/api/opml/export"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", startsWith("attachment; filename=\"abonnements-")))
                .andExpect(content().string(containsString("xmlUrl=\"https://solo.example.invalid/feed\"")));
    }

    @Test
    void readsAndWritesSettings() throws Exception {
        mvc.perform(get("/api/settings")).andExpect(jsonPath("$.viewMode").value("expanded"));
        mvc.perform(put("/api/settings").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'viewMode':'compact','autoMarkRead':false}")))
                .andExpect(jsonPath("$.viewMode").value("compact"))
                .andExpect(jsonPath("$.autoMarkRead").value(false))
                .andExpect(jsonPath("$.showVideoDuration").value(false));
        mvc.perform(put("/api/settings").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'showVideoDuration':true}")))
                .andExpect(jsonPath("$.showVideoDuration").value(true));
        mvc.perform(put("/api/settings").contentType(MediaType.APPLICATION_JSON).content(json("{'viewMode':'x'}")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void pagesAndStatsOverApi() throws Exception {
        serve("/seite", "saved-page.html", "text/html; charset=utf-8");
        String saved = mvc.perform(post("/api/pages").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'url':'" + url("/seite") + "','saveFolderIds':[]}")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.existing").value(false))
                .andExpect(jsonPath("$.error").doesNotExist())
                .andExpect(jsonPath("$.feeds[0].type").value("rss"))
                .andExpect(jsonPath("$.page.origin").value("PAGE"))
                .andExpect(jsonPath("$.page.fetchFailed").value(false))
                .andExpect(jsonPath("$.page.title").value("Wärmepumpen im Altbau"))
                .andReturn().getResponse().getContentAsString();
        String pageId = saved.replaceAll("(?s).*?\"page\":\\{\"id\":(\\d+).*", "$1");
        mvc.perform(post("/api/pages").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'url':'" + url("/seite") + "'}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.existing").value(true));
        mvc.perform(post("/api/pages").contentType(MediaType.APPLICATION_JSON).content(json("{'url':''}")))
                .andExpect(status().isBadRequest());

        mvc.perform(get("/api/articles").param("origin", "PAGE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].origin").value("PAGE"));
        mvc.perform(get("/api/articles").param("origin", "FEED")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/counts")).andExpect(jsonPath("$.pagesUnread").value(1));
        mvc.perform(get("/api/subscriptions")).andExpect(jsonPath("$.pagesUnread").value(1));
        mvc.perform(post("/api/pages/" + pageId + "/refetch"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(Integer.parseInt(pageId)));

        // Geöffnete Artikel, auch per sendBeacon als Text
        mvc.perform(post("/api/articles/opened").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'ids':[" + pageId + "]}")))
                .andExpect(jsonPath("$.updated").value(1));
        mvc.perform(post("/api/articles/opened").contentType(MediaType.TEXT_PLAIN)
                        .content("{\"ids\":[" + pageId + "]}"))
                .andExpect(jsonPath("$.updated").value(0));
        mvc.perform(post("/api/articles/opened").contentType(MediaType.TEXT_PLAIN).content("{}"))
                .andExpect(status().isBadRequest());

        mvc.perform(delete("/api/pages/" + pageId)).andExpect(status().isNoContent());
        mvc.perform(delete("/api/pages/" + pageId)).andExpect(status().isNotFound());

        Feed feed = feed("https://example.org/stats.xml", "Statistik-Feed", null);
        mvc.perform(get("/api/stats/feeds"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].feedId").value(feed.getId()))
                .andExpect(jsonPath("$[0].status").value("OK"))
                .andExpect(jsonPath("$[0].openedPercent").doesNotExist());
        mvc.perform(get("/api/stats/daily").param("days", "7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(7)))
                .andExpect(jsonPath("$[6].day").value(java.time.LocalDate.now().toString()));
        mvc.perform(get("/api/stats/daily").param("days", "400")).andExpect(status().isBadRequest());
    }

    @Test
    void feedToolsOverApi() throws Exception {
        serve("/news/", "web-news.html", "text/html; charset=utf-8");
        String scraper = "'scraper':{'itemSelector':'article.teaser','titleSelector':'h2','linkSelector':'a.more',"
                + "'dateSelector':'time, .datum','dateFormat':'dd.MM.yyyy','summarySelector':'p.lead'}";
        mvc.perform(post("/api/feeds/web-preview").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'url':'" + url("/news/") + "'," + scraper + "}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(4))
                .andExpect(jsonPath("$.valid").value(3))
                .andExpect(jsonPath("$.items[2].missing[0]").value("Link"));
        mvc.perform(post("/api/feeds/web-preview").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'url':'" + url("/news/") + "','scraper':{'itemSelector':'li'}}")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(containsString("Titel")));

        String created = mvc.perform(post("/api/feeds").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'url':'" + url("/news/") + "'," + scraper + "}")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sourceType").value("WEB"))
                .andExpect(jsonPath("$.paused").value(false))
                .andExpect(jsonPath("$.unreadCount").value(3))
                .andReturn().getResponse().getContentAsString();
        String id = created.replaceAll("(?s).*?\"id\":(\\d+).*", "$1");

        mvc.perform(get("/api/feeds/" + id + "/settings"))
                .andExpect(jsonPath("$.sourceType").value("WEB"))
                .andExpect(jsonPath("$.scraper.itemSelector").value("article.teaser"))
                .andExpect(jsonPath("$.removeSelectors", hasSize(0)));
        String settings = "{'customTitle':'Stadtwerke','fetchIntervalMinutes':60,'paused':true,'fullText':false,"
                + "'removeSelectors':['p'],'rewriteRules':[{'type':'REPLACE','target':'TITLE','pattern':'Neue',"
                + "'replacement':'Mehr'}]," + scraper + "}";
        mvc.perform(post("/api/feeds/" + id + "/settings/preview").contentType(MediaType.APPLICATION_JSON)
                        .content(json(settings)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.before.title").value("Sommerfest"))
                .andExpect(jsonPath("$.before.content").value(containsString("Ohne Datum")))
                .andExpect(jsonPath("$.after.content").doesNotExist())
                .andExpect(jsonPath("$.fullTextRequested").value(false));
        mvc.perform(put("/api/feeds/" + id + "/settings").contentType(MediaType.APPLICATION_JSON)
                        .content(json(settings)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.customTitle").value("Stadtwerke"))
                .andExpect(jsonPath("$.paused").value(true))
                .andExpect(jsonPath("$.rewriteRules[0].replacement").value("Mehr"));
        mvc.perform(put("/api/feeds/" + id + "/settings").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'fetchIntervalMinutes':5," + scraper + "}")))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/feeds/" + id + "/reprocess"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.processed").value(3));
        mvc.perform(get("/api/articles").param("feedId", id))
                .andExpect(jsonPath("$.items[*].title", hasItem("Mehr Ladesäulen am Markt")))
                .andExpect(jsonPath("$.items[*].summary", hasItem(nullValue())));
        mvc.perform(get("/api/feeds/" + id)).andExpect(jsonPath("$.title").value("Stadtwerke"));
    }

    // --- Querschnitt -----------------------------------------------------------------------------

    @Test
    void setsSecurityHeadersAndRejectsForeignOrigins() throws Exception {
        mvc.perform(get("/api/settings"))
                .andExpect(header().string("Content-Security-Policy", containsString("script-src 'self'")))
                .andExpect(header().string("Content-Security-Policy",
                        containsString("frame-src https://www.youtube-nocookie.com;")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
        mvc.perform(put("/api/settings").header("Origin", "https://evil.example.com").header("Host", "localhost:8080")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/settings").header("Origin", "http://localhost:8080").header("Host", "localhost:8080")
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isOk());
    }

    @Test
    void servesSpaFallbackForNonApiPaths() throws Exception {
        mvc.perform(get("/feed/12")).andExpect(status().isOk());
        mvc.perform(get("/index.html")).andExpect(status().isOk());
        mvc.perform(get("/api/unbekannt")).andExpect(status().isNotFound())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
    }

    // --- Regeln und Benachrichtigungen ----------------------------------------------------------

    @Test
    void manageRulesOverApi() throws Exception {
        Feed feed = feed("https://a.example/feed", "Blog", null);
        article(feed, "Release 1.0", "Neu", T0);
        String body = json("{'name':'Releases','conditions':[{'field':'TITLE','operator':'CONTAINS','value':'release'}],"
                + "'actions':[{'type':'STAR'},{'type':'NOTIFY','priority':4}]}");
        String created = mvc.perform(post("/api/rules").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.scopeType").value("ALL"))
                .andExpect(jsonPath("$.matchMode").value("ALL"))
                .andExpect(jsonPath("$.actions[1].priority").value(4))
                .andReturn().getResponse().getContentAsString();
        long id = Long.parseLong(created.replaceAll(".*\"id\":(\\d+).*", "$1"));

        mvc.perform(post("/api/rules/test").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(jsonPath("$.checked").value(1))
                .andExpect(jsonPath("$.matches[0].title").value("Release 1.0"));
        mvc.perform(post("/api/rules/" + id + "/apply").param("dryRun", "true"))
                .andExpect(jsonPath("$.updated").value(1));
        mvc.perform(patch("/api/rules/" + id).contentType(MediaType.APPLICATION_JSON).content(json("{'enabled':false}")))
                .andExpect(jsonPath("$.enabled").value(false))
                .andExpect(jsonPath("$.conditions", hasSize(1)));
        mvc.perform(get("/api/rules")).andExpect(jsonPath("$", hasSize(1)));

        mvc.perform(post("/api/rules").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'name':'X','actions':[{'type':'EXPLODE'}]}")))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/rules").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'name':'X','conditions':[{'field':'TITLE','operator':'REGEX','value':'('}],"
                                + "'actions':[{'type':'STAR'}]}")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.startsWith("Ungültiger regulärer Ausdruck")));

        mvc.perform(put("/api/feeds/" + feed.getId() + "/notify"))
                .andExpect(jsonPath("$.notifyOnNew").value(true));
        mvc.perform(get("/api/subscriptions"))
                .andExpect(jsonPath("$.feeds[0].notifyOnNew").value(true));
        mvc.perform(delete("/api/feeds/" + feed.getId() + "/notify"))
                .andExpect(jsonPath("$.notifyOnNew").value(false));

        mvc.perform(delete("/api/rules/" + id)).andExpect(status().isNoContent());
        mvc.perform(get("/api/rules/" + id)).andExpect(status().isNotFound());
    }

    @Test
    void notificationSettingsNeverContainSecrets() throws Exception {
        mvc.perform(get("/api/notifications/settings"))
                .andExpect(jsonPath("$.serverUrl").value("https://ntfy.sh"))
                .andExpect(jsonPath("$.topic").doesNotExist())
                .andExpect(jsonPath("$.hasToken").value(false))
                .andExpect(jsonPath("$.quietStart").value("22:00"));
        mvc.perform(put("/api/notifications/settings").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'topic':'mein-topic','token':'tk_geheim','defaultPriority':4}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasToken").value(true))
                .andExpect(jsonPath("$.defaultPriority").value(4))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("tk_geheim"))));
        mvc.perform(post("/api/notifications/test").header("Origin", "https://evil.example"))
                .andExpect(status().isForbidden());
    }

    @Test
    void rejectsBeaconsWithoutContent() throws Exception {
        for (String path : new String[]{"/api/articles/mark-read", "/api/articles/opened", "/api/ai/signals"}) {
            for (String body : new String[]{"null", "{}", "kaputt"}) {
                mvc.perform(post(path).contentType(MediaType.TEXT_PLAIN).content(body)).andExpect(status().isBadRequest());
            }
        }
    }
}
