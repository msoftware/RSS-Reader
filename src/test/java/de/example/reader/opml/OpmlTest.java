package de.example.reader.opml;

import de.example.reader.domain.Feed;
import de.example.reader.domain.FeedFolder;
import de.example.reader.service.ApiException;
import de.example.reader.support.Fixtures;
import de.example.reader.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OpmlTest extends IntegrationTest {

    @Autowired
    OpmlImportService importService;
    @Autowired
    OpmlExportService exportService;

    private OpmlImportReport importFixture(String name) {
        return importService.importOpml(new ByteArrayInputStream(Fixtures.bytes(name)));
    }

    /** Abo-URL → Ordnername (oder "-") als Vergleichsbasis. */
    private Map<String, String> snapshot() {
        Map<String, String> result = new TreeMap<>();
        for (Feed feed : inTx(() -> feedRepository.findAllOrdered())) {
            result.put(feed.getFeedUrl(), feed.getFolder() == null ? "-" : feed.getFolder().getName());
        }
        return result;
    }

    @Test
    void importsNestedFoldersAndReportsDuplicatesAndErrors() {
        FeedFolder existing = folder("Nachrichten");
        OpmlImportReport report = importFixture("feedly.opml");

        assertThat(report.created()).isEqualTo(4);
        assertThat(report.createdFolders()).containsExactly("Technik", "Technik / Linux");
        assertThat(report.skipped()).extracting(OpmlImportReport.Item::url)
                .containsExactly("https://heise.example.invalid/rss/heise-atom.xml");
        assertThat(report.failed()).extracting(OpmlImportReport.Item::url).containsExactly("ftp://ftp.example.org/feed");

        Map<String, String> feeds = snapshot();
        assertThat(feeds).containsEntry("https://heise.example.invalid/rss/heise-atom.xml", "Technik")
                .containsEntry("https://lwn.example.invalid/headlines/rss", "Technik / Linux")
                .containsEntry("https://tagesschau.example.invalid/index~rss2.xml", "Nachrichten")
                .containsEntry("https://solo.example.invalid/feed", "-");
        assertThat(inTx(() -> feedFolderRepository.findByNameIgnoreCase("Nachrichten")).orElseThrow().getId())
                .isEqualTo(existing.getId());
        Feed heise = inTx(() -> feedRepository.findByFeedUrl("https://heise.example.invalid/rss/heise-atom.xml"))
                .orElseThrow();
        assertThat(heise.getTitle()).isEqualTo("heise online");
        assertThat(heise.getSiteUrl()).isEqualTo("https://heise.example.invalid/");

        OpmlImportReport again = importFixture("feedly.opml");
        assertThat(again.created()).isZero();
        assertThat(again.skipped()).hasSize(5);
    }

    @Test
    void exportImportRoundTrip() {
        importFixture("feedly.opml");
        Map<String, String> before = snapshot();
        byte[] exported = exportService.export();
        String xml = new String(exported, StandardCharsets.UTF_8);
        assertThat(xml).contains("<opml version=\"2.0\">")
                .contains("type=\"rss\"")
                .contains("xmlUrl=\"https://lwn.example.invalid/headlines/rss\"")
                .contains("htmlUrl=\"https://lwn.example.invalid\"")
                .contains("<outline text=\"Technik / Linux\" title=\"Technik / Linux\">");
        assertThat(exportService.fileName()).matches("abonnements-\\d{4}-\\d{2}-\\d{2}\\.opml");

        cleanDatabase();
        OpmlImportReport report = importService.importOpml(new ByteArrayInputStream(exported));
        assertThat(report.created()).isEqualTo(4);
        assertThat(report.failed()).isEmpty();
        assertThat(snapshot()).isEqualTo(before);
    }

    @Test
    void rejectsInvalidFiles() {
        assertThatThrownBy(() -> importFixture("xxe.opml")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> importFixture("rss20.xml")).isInstanceOf(ApiException.class)
                .hasMessage("Die Datei ist kein OPML-Dokument.");
        assertThatThrownBy(() -> importService.importOpml(new ByteArrayInputStream("kein xml".getBytes())))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> importService.importOpml(new ByteArrayInputStream(
                "<opml version=\"2.0\"><head/></opml>".getBytes()))).isInstanceOf(ApiException.class);
    }

    @Test
    void parsesOpml1WithoutTitles() {
        String opml = """
                <opml version="1.0"><body>
                  <outline text="Ordner"><outline text="Feed" xmlUrl="https://a.example.invalid/rss"/></outline>
                  <outline xmlUrl="https://b.example.invalid/rss"/>
                </body></opml>""";
        List<OpmlParser.Entry> entries = OpmlParser.parse(new ByteArrayInputStream(opml.getBytes()));
        assertThat(entries).containsExactly(
                new OpmlParser.Entry("https://a.example.invalid/rss", null, "Feed", "Ordner"),
                new OpmlParser.Entry("https://b.example.invalid/rss", null, null, null));
    }

    /** OPML erlaubt Einträge unter einem Abo; sie dürfen nicht stillschweigend verloren gehen. */
    @Test
    void parsesFeedsNestedBelowAFeed() {
        String opml = """
                <opml version="2.0"><body>
                  <outline text="Ordner"><outline text="Blog" xmlUrl="https://a.example.invalid/rss">
                    <outline text="Kommentare" xmlUrl="https://a.example.invalid/comments"/>
                  </outline></outline>
                </body></opml>""";
        assertThat(OpmlParser.parse(new ByteArrayInputStream(opml.getBytes()))).containsExactly(
                new OpmlParser.Entry("https://a.example.invalid/rss", null, "Blog", "Ordner"),
                new OpmlParser.Entry("https://a.example.invalid/comments", null, "Kommentare", "Ordner"));
    }
}
