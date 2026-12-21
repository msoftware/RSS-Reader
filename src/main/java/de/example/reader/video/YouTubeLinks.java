package de.example.reader.video;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Adressen von YouTube: Video-IDs aus Links, Feed-Adressen für Kanäle und Playlists und der Feed ohne Shorts.
 * YouTube bietet je Kanal {@code /feeds/videos.xml?channel_id=UC…} und je Playlist
 * {@code /feeds/videos.xml?playlist_id=…}, jeweils mit den 15 neuesten Videos. Die Playlist {@code UULF…} (statt
 * {@code UC…}) enthält die Videos eines Kanals ohne Shorts; sie ist nicht dokumentiert.
 */
@Component
public class YouTubeLinks {

    private static final Pattern VIDEO_ID = Pattern.compile("[A-Za-z0-9_-]{11}");
    private static final Pattern CHANNEL_ID = Pattern.compile("UC[A-Za-z0-9_-]{22}");
    private static final Pattern PLAYLIST_ID = Pattern.compile("[A-Za-z0-9_-]{10,64}");
    private static final Pattern HOST = Pattern.compile("(?i)([a-z0-9-]+\\.)*(youtube\\.com|youtube-nocookie\\.com|youtu\\.be)");
    private static final Pattern CHANNEL_IN_HTML = Pattern.compile(
            "\"(?:channelId|externalId|browseId)\":\"(UC[A-Za-z0-9_-]{22})\"|itemprop=\"channelId\" content=\"(UC[A-Za-z0-9_-]{22})\"");

    private final String base;

    public YouTubeLinks(@Value("${reader.youtube.base-url:https://www.youtube.com}") String base) {
        this.base = base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
    }

    /** Video-ID eines Links auf ein YouTube-Video ({@code watch?v=}, {@code youtu.be/}, {@code /shorts/}, …). */
    public Optional<String> videoId(String link) {
        URI uri = parse(link);
        if (uri == null || !isYouTube(uri)) {
            return Optional.empty();
        }
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        String path = uri.getPath() == null ? "" : uri.getPath();
        String candidate = null;
        if (host.endsWith("youtu.be")) {
            candidate = firstSegment(path);
        } else if (path.equals("/watch")) {
            candidate = query(uri, "v");
        } else {
            for (String prefix : new String[]{"/shorts/", "/live/", "/embed/", "/v/"}) {
                if (path.startsWith(prefix)) {
                    candidate = firstSegment(path.substring(prefix.length() - 1));
                }
            }
        }
        return candidate != null && VIDEO_ID.matcher(candidate).matches() ? Optional.of(candidate) : Optional.empty();
    }

    /** Ob die Adresse zu YouTube gehört (oder zur eingestellten Basis-URL, in Tests). */
    public boolean isYouTube(String url) {
        URI uri = parse(url);
        return uri != null && isYouTube(uri);
    }

    /**
     * Feed-Adresse, wenn sie sich ohne Laden der Seite ergibt: Kanal ({@code /channel/UC…}), Playlist
     * ({@code /playlist?list=…}) oder schon ein Feed. Sonst leer, z. B. für {@code /@name} oder ein Video.
     */
    public Optional<String> directFeedUrl(String url) {
        URI uri = parse(url);
        if (uri == null || !isYouTube(uri)) {
            return Optional.empty();
        }
        String path = uri.getPath() == null ? "" : uri.getPath();
        if (path.equals("/feeds/videos.xml")) {
            String channel = query(uri, "channel_id");
            if (channel != null && CHANNEL_ID.matcher(channel).matches()) {
                return Optional.of(channelFeed(channel));
            }
            String playlist = query(uri, "playlist_id");
            if (playlist != null && PLAYLIST_ID.matcher(playlist).matches()) {
                return Optional.of(playlistFeed(playlist));
            }
            return Optional.empty();
        }
        if (path.startsWith("/channel/")) {
            String channel = firstSegment(path.substring("/channel".length()));
            if (channel != null && CHANNEL_ID.matcher(channel).matches()) {
                return Optional.of(channelFeed(channel));
            }
        }
        if (path.equals("/playlist")) {
            String playlist = query(uri, "list");
            if (playlist != null && PLAYLIST_ID.matcher(playlist).matches()) {
                return Optional.of(playlistFeed(playlist));
            }
        }
        return Optional.empty();
    }

    /** Kanal-ID aus dem HTML einer Video- oder Kanalseite. */
    public Optional<String> channelIdFromHtml(String html) {
        if (html == null) {
            return Optional.empty();
        }
        Matcher m = CHANNEL_IN_HTML.matcher(html);
        if (m.find()) {
            return Optional.of(m.group(1) != null ? m.group(1) : m.group(2));
        }
        return Optional.empty();
    }

    public String channelFeed(String channelId) {
        return base + "/feeds/videos.xml?channel_id=" + channelId;
    }

    public String playlistFeed(String playlistId) {
        return base + "/feeds/videos.xml?playlist_id=" + playlistId;
    }

    /** Der Kanal-Feed ohne Shorts ({@code UULF…}); andere Adressen bleiben unverändert. */
    public String withoutShorts(String feedUrl) {
        URI uri = parse(feedUrl);
        if (uri == null || !isYouTube(uri) || !"/feeds/videos.xml".equals(uri.getPath())) {
            return feedUrl;
        }
        String channel = query(uri, "channel_id");
        if (channel == null || !CHANNEL_ID.matcher(channel).matches()) {
            return feedUrl;
        }
        return playlistFeed("UULF" + channel.substring(2));
    }

    /** Ob die Adresse ein Kanal-Feed ist, für den es eine Variante ohne Shorts gibt. */
    public boolean isChannelFeed(String feedUrl) {
        return !withoutShorts(feedUrl).equals(feedUrl);
    }

    public String watchUrl(String videoId) {
        return "https://www.youtube.com/watch?v=" + videoId;
    }

    private boolean isYouTube(URI uri) {
        if (uri.getHost() == null) {
            return false;
        }
        if (HOST.matcher(uri.getHost()).matches()) {
            return true;
        }
        URI own = parse(base);
        return own != null && own.getHost() != null && own.getHost().equalsIgnoreCase(uri.getHost())
                && own.getPort() == uri.getPort();
    }

    private static URI parse(String url) {
        if (url == null || url.isBlank()) {
            return null;
        }
        try {
            URI uri = new URI(url.strip());
            String scheme = uri.getScheme();
            return scheme != null && (scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https")) ? uri : null;
        } catch (Exception e) {
            return null;
        }
    }

    private static String firstSegment(String path) {
        if (path == null || path.length() < 2) {
            return null;
        }
        String rest = path.substring(1);
        int slash = rest.indexOf('/');
        return slash < 0 ? rest : rest.substring(0, slash);
    }

    private static String query(URI uri, String name) {
        String raw = uri.getRawQuery();
        if (raw == null) {
            return null;
        }
        for (String pair : raw.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0 && pair.substring(0, eq).equals(name)) {
                return URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8);
            }
        }
        return null;
    }
}
