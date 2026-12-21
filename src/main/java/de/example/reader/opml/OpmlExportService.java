package de.example.reader.opml;

import de.example.reader.domain.Feed;
import de.example.reader.domain.FeedFolder;
import de.example.reader.domain.SourceType;
import de.example.reader.process.FeedSettingsCodec;
import de.example.reader.process.ScraperConfig;
import de.example.reader.repository.FeedFolderRepository;
import de.example.reader.repository.FeedRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import java.io.ByteArrayOutputStream;
import java.time.Clock;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Export aller Abos als OPML 2.0 (FA-9.5). */
@Service
public class OpmlExportService {

    /** Namensraum für die eigenen Attribute von Web-Feeds (FA-E.5.4). */
    public static final String NAMESPACE = "urn:x-rss-reader:opml:1";
    public static final String PREFIX = "reader";

    private final FeedRepository feeds;
    private final FeedFolderRepository folders;
    private final FeedSettingsCodec codec;
    private final Clock clock;

    public OpmlExportService(FeedRepository feeds, FeedFolderRepository folders, FeedSettingsCodec codec,
                             Clock clock) {
        this.feeds = feeds;
        this.folders = folders;
        this.codec = codec;
        this.clock = clock;
    }

    public String fileName() {
        return "abonnements-" + DateTimeFormatter.ISO_LOCAL_DATE.format(clock.instant().atZone(ZoneOffset.UTC)) + ".opml";
    }

    @Transactional(readOnly = true)
    public byte[] export() {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            Document doc = factory.newDocumentBuilder().newDocument();
            Element opml = doc.createElement("opml");
            opml.setAttribute("version", "2.0");
            doc.appendChild(opml);

            Element head = doc.createElement("head");
            opml.appendChild(head);
            appendText(doc, head, "title", "RSS Reader Abonnements");
            appendText(doc, head, "dateCreated",
                    DateTimeFormatter.RFC_1123_DATE_TIME.format(clock.instant().atZone(ZoneOffset.UTC)));

            Element body = doc.createElement("body");
            opml.appendChild(body);

            Map<Long, List<Feed>> byFolder = new LinkedHashMap<>();
            List<Feed> withoutFolder = new ArrayList<>();
            List<Feed> all = feeds.findAllOrdered();
            if (all.stream().anyMatch(f -> f.getSourceType() == SourceType.WEB)) {
                // Nur mit Web-Feeds: andere Reader ignorieren die Attribute (FA-E.5.4)
                opml.setAttributeNS(XMLConstants.XMLNS_ATTRIBUTE_NS_URI, "xmlns:" + PREFIX, NAMESPACE);
            }
            for (Feed feed : all) {
                if (feed.getFolderId() == null) {
                    withoutFolder.add(feed);
                } else {
                    byFolder.computeIfAbsent(feed.getFolderId(), k -> new ArrayList<>()).add(feed);
                }
            }
            for (FeedFolder folder : folders.findAllByOrderByPositionAscNameAsc()) {
                Element outline = doc.createElement("outline");
                outline.setAttribute("text", folder.getName());
                outline.setAttribute("title", folder.getName());
                for (Feed feed : byFolder.getOrDefault(folder.getId(), List.of())) {
                    outline.appendChild(feedOutline(doc, feed));
                }
                body.appendChild(outline);
            }
            for (Feed feed : withoutFolder) {
                body.appendChild(feedOutline(doc, feed));
            }

            TransformerFactory tf = TransformerFactory.newInstance();
            tf.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            Transformer transformer = tf.newTransformer();
            transformer.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
            transformer.setOutputProperty(OutputKeys.INDENT, "yes");
            transformer.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "2");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            transformer.transform(new DOMSource(doc), new StreamResult(out));
            return out.toByteArray();
        } catch (ParserConfigurationException | TransformerException e) {
            throw new IllegalStateException("OPML-Export fehlgeschlagen", e);
        }
    }

    private Element feedOutline(Document doc, Feed feed) {
        Element outline = doc.createElement("outline");
        outline.setAttribute("type", "rss");
        outline.setAttribute("text", feed.getDisplayTitle());
        outline.setAttribute("title", feed.getDisplayTitle());
        outline.setAttribute("xmlUrl", feed.getFeedUrl());
        if (feed.getSiteUrl() != null) {
            outline.setAttribute("htmlUrl", feed.getSiteUrl());
        }
        ScraperConfig config = feed.getSourceType() == SourceType.WEB ? codec.scraperConfig(feed) : null;
        if (config != null) {
            reader(outline, "type", "web");
            reader(outline, "itemSelector", config.itemSelector());
            reader(outline, "titleSelector", config.titleSelector());
            reader(outline, "linkSelector", config.linkSelector());
            reader(outline, "dateSelector", config.dateSelector());
            reader(outline, "dateFormat", config.dateFormat());
            reader(outline, "summarySelector", config.summarySelector());
            reader(outline, "imageSelector", config.imageSelector());
        }
        return outline;
    }

    private static void reader(Element outline, String name, String value) {
        if (value != null) {
            outline.setAttributeNS(NAMESPACE, PREFIX + ":" + name, value);
        }
    }

    private static void appendText(Document doc, Element parent, String name, String text) {
        Element element = doc.createElement(name);
        element.setTextContent(text);
        parent.appendChild(element);
    }
}
