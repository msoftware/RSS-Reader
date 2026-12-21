package de.example.reader.fetch;

import com.rometools.modules.itunes.EntryInformation;
import com.rometools.modules.itunes.ITunes;
import com.rometools.modules.mediarss.MediaEntryModule;
import com.rometools.modules.mediarss.MediaModule;
import com.rometools.modules.mediarss.types.MediaContent;
import com.rometools.modules.mediarss.types.MediaGroup;
import com.rometools.modules.mediarss.types.Metadata;
import com.rometools.modules.mediarss.types.Thumbnail;
import com.rometools.rome.feed.synd.SyndCategory;
import com.rometools.rome.feed.synd.SyndContent;
import com.rometools.rome.feed.synd.SyndEnclosure;
import com.rometools.rome.feed.synd.SyndEntry;
import com.rometools.rome.feed.synd.SyndFeed;
import com.rometools.rome.feed.synd.SyndImage;
import com.rometools.rome.feed.synd.SyndLink;
import com.rometools.rome.feed.synd.SyndPerson;
import com.rometools.rome.io.FeedException;
import com.rometools.rome.io.SyndFeedInput;
import com.rometools.rome.io.XmlReader;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Entities;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Parst RSS 0.9x, 1.0, 2.0 und Atom 0.3, 1.0 mit ROME (FA-2.5) und bereitet die Artikel auf
 * (FA-2.6, FA-2.7). DTDs sind abgeschaltet (Schutz vor XXE).
 */
@Component
public class FeedParser {

    private final HtmlSanitizer sanitizer;

    public FeedParser(HtmlSanitizer sanitizer) {
        this.sanitizer = sanitizer;
    }

    /**
     * @param body        Rohdaten des Feeds
     * @param contentType Content-Type-Header (für die Zeichenkodierung), darf {@code null} sein
     * @param feedUrl     URL des Feeds, Basis für relative Links
     * @param fetchedAt   Abrufzeitpunkt, gilt bei fehlendem Datum
     */
    public ParsedFeed parse(byte[] body, String contentType, String feedUrl, Instant fetchedAt) throws FetchException {
        SyndFeed feed;
        try (XmlReader reader = new XmlReader(new ByteArrayInputStream(body), contentType, true)) {
            SyndFeedInput input = new SyndFeedInput();
            input.setAllowDoctypes(false);
            input.setXmlHealerOn(true);
            feed = input.build(reader);
        } catch (FeedException | IOException | IllegalArgumentException e) {
            String reason = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            throw new FetchException("Kein gültiger RSS- oder Atom-Feed: " + TextUtils.limit(reason, 300), e);
        }

        String siteUrl = UrlUtils.resolve(feedUrl, feed.getLink());
        if (siteUrl == null || siteUrl.equals(feedUrl) || !UrlUtils.isHttpUrl(siteUrl)) {
            // Atom-Feeds nennen manchmal nur rel="self"; dann die alternative Seite oder den Host nehmen
            siteUrl = feed.getLinks().stream()
                    .filter(l -> l.getRel() == null || "alternate".equals(l.getRel()))
                    .map(l -> UrlUtils.resolve(feedUrl, l.getHref()))
                    .filter(u -> UrlUtils.isHttpUrl(u) && !u.equals(feedUrl))
                    .findFirst().orElseGet(() -> UrlUtils.origin(feedUrl));
        }
        SyndPerson channel = youTubeChannel(feed);
        if (channel != null && UrlUtils.isHttpUrl(channel.getUri())) {
            // Kanal-Playlists verweisen nur auf sich selbst; die Website ist die Kanalseite
            siteUrl = channel.getUri();
        }
        String base = siteUrl != null ? siteUrl : feedUrl;

        List<ParsedEntry> entries = new ArrayList<>();
        for (SyndEntry entry : feed.getEntries()) {
            entries.add(parseEntry(entry, base, fetchedAt));
        }

        String favicon = UrlUtils.faviconFor(siteUrl != null ? siteUrl : feedUrl);
        SyndImage image = feed.getImage();
        if (favicon == null && image != null) {
            favicon = UrlUtils.resolve(base, image.getUrl());
        }
        return new ParsedFeed(
                TextUtils.limit(feedTitle(feed), 500),
                TextUtils.limit(siteUrl, 2048),
                TextUtils.limit(plain(feed.getDescription()), 2000),
                TextUtils.limit(favicon, 2048),
                entries);
    }

    /**
     * Titel des Feeds. Die automatischen Playlists eines YouTube-Kanals ({@code UULF…} ohne Shorts) heißen nur
     * „Videos“; dort ist der Kanalname als Autor angegeben.
     */
    private static String feedTitle(SyndFeed feed) {
        SyndPerson channel = youTubeChannel(feed);
        return channel != null ? channel.getName().strip() : plain(feed.getTitle());
    }

    /** Der Kanal als Autor einer automatischen Kanal-Playlist von YouTube ({@code yt:playlist:UU…}), sonst null. */
    private static SyndPerson youTubeChannel(SyndFeed feed) {
        String uri = feed.getUri();
        if (uri == null || !uri.startsWith("yt:playlist:UU")) {
            return null;
        }
        for (SyndPerson person : feed.getAuthors()) {
            if (TextUtils.blankToNull(person.getName()) != null) {
                return person;
            }
        }
        return null;
    }

    private ParsedEntry parseEntry(SyndEntry entry, String feedBase, Instant fetchedAt) {
        String link = UrlUtils.resolve(feedBase, entry.getLink());
        if (link == null) {
            link = entry.getLinks().stream()
                    .filter(l -> l.getRel() == null || "alternate".equals(l.getRel()))
                    .map(SyndLink::getHref)
                    .map(h -> UrlUtils.resolve(feedBase, h))
                    .filter(java.util.Objects::nonNull)
                    .findFirst().orElse(null);
        }
        if (link != null && !UrlUtils.isHttpUrl(link)) {
            link = null;
        }
        String title = plain(entry.getTitle());
        Instant published = toInstant(entry.getPublishedDate());
        if (published == null) {
            published = toInstant(entry.getUpdatedDate());
        }
        if (published == null || published.isAfter(fetchedAt.plus(Duration.ofHours(1)))) {
            // Fehlendes Datum (FA-2.5) oder Datum in der Zukunft: Abrufzeitpunkt
            published = fetchedAt;
        }

        String base = link != null ? link : feedBase;
        String content = sanitizer.sanitize(rawContent(entry), base);
        String summary = TextUtils.truncateAtWord(sanitizer.toPlainText(content), 500);

        String guid = TextUtils.blankToNull(entry.getUri());
        if (guid == null) {
            guid = link;
        }
        if (guid == null) {
            guid = TextUtils.sha256((title == null ? "" : title) + "|" + published);
        }

        String imageUrl = imageFromEnclosures(entry, base);
        if (imageUrl == null) {
            imageUrl = imageFromMedia(entry, base);
        }
        if (imageUrl == null) {
            imageUrl = sanitizer.firstImage(content);
        }

        return new ParsedEntry(
                TextUtils.limit(guid, 2048),
                TextUtils.limit(link, 2048),
                TextUtils.limit(title, 1000),
                TextUtils.limit(author(entry), 500),
                content,
                summary == null || summary.isEmpty() ? null : summary,
                imageUrl != null && imageUrl.length() <= 2048 ? imageUrl : null,
                published,
                categories(entry),
                videoDuration(entry, link));
    }

    /**
     * Laufzeit eines Videos in Sekunden (FA-E.7.3): {@code null}, wenn der Eintrag kein Video ist,
     * 0, wenn die Dauer unbekannt ist. Als Video gelten YouTube-Links, Enclosures vom Typ video/*
     * und Media-RSS-Inhalte vom Typ Video; die Dauer kommt aus Media RSS oder itunes:duration.
     */
    static Integer videoDuration(SyndEntry entry, String link) {
        boolean video = link != null && link.matches("(?i)https?://([a-z0-9-]+\\.)?(youtube\\.com|youtu\\.be)/.*");
        Long seconds = null;
        for (SyndEnclosure enclosure : entry.getEnclosures()) {
            if (enclosure.getType() != null && enclosure.getType().toLowerCase(Locale.ROOT).startsWith("video/")) {
                video = true;
            }
        }
        try {
            if (entry.getModule(MediaModule.URI) instanceof MediaEntryModule media) {
                List<MediaContent> contents = new ArrayList<>(List.of(media.getMediaContents()));
                for (MediaGroup group : media.getMediaGroups()) {
                    contents.addAll(List.of(group.getContents()));
                }
                for (MediaContent mc : contents) {
                    String medium = mc.getMedium() == null ? "" : mc.getMedium();
                    String type = mc.getType() == null ? "" : mc.getType().toLowerCase(Locale.ROOT);
                    if (medium.equalsIgnoreCase("video") || type.startsWith("video/")) {
                        video = true;
                        if (seconds == null && mc.getDuration() != null && mc.getDuration() > 0) {
                            seconds = mc.getDuration();
                        }
                    }
                }
            }
            if (video && seconds == null
                    && entry.getModule(ITunes.URI) instanceof EntryInformation itunes
                    && itunes.getDuration() != null && itunes.getDuration().getMilliseconds() > 0) {
                seconds = itunes.getDuration().getMilliseconds() / 1000;
            }
        } catch (RuntimeException ignored) {
            // Defekte Angaben ändern nichts am Artikel
        }
        if (!video) {
            return null;
        }
        return seconds == null ? 0 : (int) Math.min(seconds, Integer.MAX_VALUE);
    }

    private static List<String> categories(SyndEntry entry) {
        List<String> result = new ArrayList<>();
        for (SyndCategory category : entry.getCategories()) {
            String name = TextUtils.blankToNull(category.getName());
            if (name != null && !result.contains(name.strip())) {
                result.add(name.strip());
            }
        }
        return result;
    }

    private static String rawContent(SyndEntry entry) {
        for (SyndContent c : entry.getContents()) {
            if (c.getValue() != null && !c.getValue().isBlank()) {
                return asHtml(c);
            }
        }
        SyndContent description = entry.getDescription();
        if (description != null && description.getValue() != null) {
            return asHtml(description);
        }
        return mediaDescription(entry);
    }

    /** Beschreibung aus Media RSS ({@code media:group/media:description}), z. B. bei YouTube-Feeds. */
    private static String mediaDescription(SyndEntry entry) {
        try {
            if (!(entry.getModule(MediaModule.URI) instanceof MediaEntryModule media)) {
                return null;
            }
            List<Metadata> candidates = new ArrayList<>();
            candidates.add(media.getMetadata());
            for (MediaGroup group : media.getMediaGroups()) {
                candidates.add(group.getMetadata());
            }
            for (Metadata metadata : candidates) {
                if (metadata != null && metadata.getDescription() != null && !metadata.getDescription().isBlank()) {
                    String text = metadata.getDescription().strip();
                    return "html".equalsIgnoreCase(metadata.getDescriptionType()) ? text
                            : Entities.escape(text).replace("\n", "<br>");
                }
            }
        } catch (RuntimeException e) {
            // Defekte Media-RSS-Angaben sind kein Grund, den Artikel zu verwerfen
        }
        return null;
    }

    private static String asHtml(SyndContent content) {
        String type = content.getType() == null ? "" : content.getType().toLowerCase(Locale.ROOT);
        if (type.equals("text") || type.equals("text/plain")) {
            return Entities.escape(content.getValue()).replace("\n", "<br>");
        }
        return content.getValue();
    }

    private static String author(SyndEntry entry) {
        String author = TextUtils.blankToNull(entry.getAuthor());
        if (author == null) {
            for (SyndPerson person : entry.getAuthors()) {
                if (person.getName() != null && !person.getName().isBlank()) {
                    return person.getName().strip();
                }
            }
        }
        return author;
    }

    private static String imageFromEnclosures(SyndEntry entry, String base) {
        for (SyndEnclosure enclosure : entry.getEnclosures()) {
            String type = enclosure.getType() == null ? "" : enclosure.getType().toLowerCase(Locale.ROOT);
            String url = UrlUtils.resolve(base, enclosure.getUrl());
            if (url != null && UrlUtils.isHttpUrl(url)
                    && (type.startsWith("image/") || (type.isEmpty() && url.matches("(?i).*\\.(jpe?g|png|gif|webp|avif)(\\?.*)?$")))) {
                return url;
            }
        }
        return null;
    }

    private static String imageFromMedia(SyndEntry entry, String base) {
        try {
            if (!(entry.getModule(MediaModule.URI) instanceof MediaEntryModule media)) {
                return null;
            }
            String url = thumbnail(media.getMetadata(), base);
            if (url != null) {
                return url;
            }
            for (MediaContent mc : media.getMediaContents()) {
                url = thumbnail(mc.getMetadata(), base);
                if (url != null) {
                    return url;
                }
                if (isImage(mc) && mc.getReference() != null) {
                    url = UrlUtils.resolve(base, mc.getReference().toString());
                    if (UrlUtils.isHttpUrl(url)) {
                        return url;
                    }
                }
            }
            for (MediaGroup group : media.getMediaGroups()) {
                url = thumbnail(group.getMetadata(), base);
                if (url != null) {
                    return url;
                }
                for (MediaContent mc : group.getContents()) {
                    url = thumbnail(mc.getMetadata(), base);
                    if (url != null) {
                        return url;
                    }
                }
            }
        } catch (RuntimeException ignored) {
            // Defekte Media-RSS-Angaben sind kein Grund, den Artikel zu verwerfen
        }
        return null;
    }

    private static boolean isImage(MediaContent mc) {
        String medium = mc.getMedium() == null ? "" : mc.getMedium();
        String type = mc.getType() == null ? "" : mc.getType();
        return medium.equalsIgnoreCase("image") || type.toLowerCase(Locale.ROOT).startsWith("image/");
    }

    private static String thumbnail(Metadata metadata, String base) {
        if (metadata == null || metadata.getThumbnail() == null) {
            return null;
        }
        for (Thumbnail thumbnail : metadata.getThumbnail()) {
            if (thumbnail.getUrl() != null) {
                String url = UrlUtils.resolve(base, thumbnail.getUrl().toString());
                if (UrlUtils.isHttpUrl(url)) {
                    return url;
                }
            }
        }
        return null;
    }

    private static Instant toInstant(Date date) {
        return date == null ? null : date.toInstant();
    }

    /** Wandelt Titel mit Entities oder Markup in Klartext um. */
    static String plain(String text) {
        if (text == null) {
            return null;
        }
        String result = text;
        if (result.indexOf('<') >= 0 || result.indexOf('&') >= 0) {
            result = Jsoup.parseBodyFragment(result).text();
        }
        result = result.replaceAll("\\s+", " ").strip();
        return result.isEmpty() ? null : result;
    }
}
