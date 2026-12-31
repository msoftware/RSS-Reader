package de.example.reader.opml;

import de.example.reader.process.ScraperConfig;
import de.example.reader.service.ApiException;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.SAXException;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Liest OPML 1.0 und 2.0 (FA-9.2). Verschachtelte Ordner werden zu einer Ebene zusammengefasst,
 * der Name ist der Pfad, z. B. „Technik / Linux“. DTDs und externe Entitäten sind verboten (XXE).
 */
public final class OpmlParser {


    /** Ein Abo aus der Datei; {@code folder} ist {@code null} für Abos ohne Ordner. */
    public record Entry(String xmlUrl, String htmlUrl, String title, String folder, ScraperConfig scraper) {

        public Entry(String xmlUrl, String htmlUrl, String title, String folder) {
            this(xmlUrl, htmlUrl, title, folder, null);
        }
    }

    private OpmlParser() {
    }

    public static List<Entry> parse(InputStream in) {
        Document document;
        try {
            DocumentBuilder builder = secureFactory().newDocumentBuilder();
            builder.setErrorHandler(null);
            document = builder.parse(in);
        } catch (SAXException e) {
            throw ApiException.badRequest("Die Datei ist kein gültiges OPML: " + e.getMessage());
        } catch (IOException | ParserConfigurationException e) {
            throw ApiException.badRequest("Die Datei konnte nicht gelesen werden.");
        }
        Element root = document.getDocumentElement();
        if (root == null || !"opml".equalsIgnoreCase(localName(root))) {
            throw ApiException.badRequest("Die Datei ist kein OPML-Dokument.");
        }
        Element body = child(root, "body");
        if (body == null) {
            throw ApiException.badRequest("Das OPML-Dokument hat keinen body.");
        }
        List<Entry> result = new ArrayList<>();
        walk(body, null, result);
        return result;
    }

    private static void walk(Element parent, String path, List<Entry> result) {
        for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (!(node instanceof Element outline) || !"outline".equalsIgnoreCase(localName(outline))) {
                continue;
            }
            String name = attr(outline, "title");
            if (name == null) {
                name = attr(outline, "text");
            }
            String xmlUrl = attr(outline, "xmlUrl");
            if (xmlUrl != null) {
                result.add(new Entry(xmlUrl, attr(outline, "htmlUrl"), name, path, scraper(outline)));
                // Einträge unter einem Abo sind erlaubt; sie landen im selben Ordner
                walk(outline, path, result);
            } else if (child(outline, "outline") != null) {
                String folderName = name == null ? "Ohne Namen" : name;
                walk(outline, path == null ? folderName : path + " / " + folderName, result);
            }
        }
    }

    /** Selektoren eines Web-Feeds aus dem eigenen Namensraum (FA-E.5.4), sonst {@code null}. */
    private static ScraperConfig scraper(Element outline) {
        if (!"web".equals(readerAttr(outline, "type"))) {
            return null;
        }
        return new ScraperConfig(readerAttr(outline, "itemSelector"), readerAttr(outline, "titleSelector"),
                readerAttr(outline, "linkSelector"), readerAttr(outline, "dateSelector"),
                readerAttr(outline, "dateFormat"), readerAttr(outline, "summarySelector"),
                readerAttr(outline, "imageSelector"));
    }

    private static String readerAttr(Element element, String name) {
        String value = element.getAttributeNS(OpmlExportService.NAMESPACE, name);
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static DocumentBuilderFactory secureFactory() throws ParserConfigurationException {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
        factory.setXIncludeAware(false);
        factory.setExpandEntityReferences(false);
        return factory;
    }

    private static String localName(Node node) {
        return node.getLocalName() != null ? node.getLocalName() : node.getNodeName();
    }

    private static Element child(Element parent, String name) {
        for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (node instanceof Element e && name.equalsIgnoreCase(localName(e))) {
                return e;
            }
        }
        return null;
    }

    /** Attribut ohne Beachtung der Groß-/Kleinschreibung (manche Reader schreiben „xmlurl“). */
    private static String attr(Element element, String name) {
        var attributes = element.getAttributes();
        for (int i = 0; i < attributes.getLength(); i++) {
            Node a = attributes.item(i);
            String attrName = a.getLocalName() != null ? a.getLocalName() : a.getNodeName();
            if (a.getNamespaceURI() == null && attrName.equalsIgnoreCase(name)) {
                String value = a.getNodeValue();
                return value == null || value.isBlank() ? null : value.strip();
            }
        }
        return null;
    }
}
