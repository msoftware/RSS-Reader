package de.example.reader.video;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class YouTubeLinksTest {

    static final String CHANNEL = "UCsXVk37bltHxD1rDPwtNM8Q";
    final YouTubeLinks links = new YouTubeLinks("https://www.youtube.com");

    @Test
    void extractsVideoIdsFromAllLinkForms() {
        assertThat(links.videoId("https://www.youtube.com/watch?v=h_eoe--f5Jk")).hasValue("h_eoe--f5Jk");
        assertThat(links.videoId("https://m.youtube.com/watch?feature=share&v=h_eoe--f5Jk&t=10")).hasValue("h_eoe--f5Jk");
        assertThat(links.videoId("https://youtu.be/h_eoe--f5Jk?si=x")).hasValue("h_eoe--f5Jk");
        assertThat(links.videoId("https://www.youtube.com/shorts/h_eoe--f5Jk")).hasValue("h_eoe--f5Jk");
        assertThat(links.videoId("https://www.youtube.com/live/h_eoe--f5Jk")).hasValue("h_eoe--f5Jk");
        assertThat(links.videoId("https://www.youtube-nocookie.com/embed/h_eoe--f5Jk")).hasValue("h_eoe--f5Jk");
        assertThat(links.videoId("https://www.youtube.com/watch?v=abc")).isEmpty();
        assertThat(links.videoId("https://www.youtube.com/@kurzgesagt")).isEmpty();
        assertThat(links.videoId("https://example.org/watch?v=h_eoe--f5Jk")).isEmpty();
        assertThat(links.videoId("javascript:alert(1)")).isEmpty();
        assertThat(links.videoId(null)).isEmpty();
    }

    @Test
    void buildsFeedUrlsForChannelsAndPlaylists() {
        String feed = "https://www.youtube.com/feeds/videos.xml?channel_id=" + CHANNEL;
        assertThat(links.directFeedUrl("https://www.youtube.com/channel/" + CHANNEL)).hasValue(feed);
        assertThat(links.directFeedUrl("https://youtube.com/channel/" + CHANNEL + "/videos")).hasValue(feed);
        assertThat(links.directFeedUrl("https://www.youtube.com/playlist?list=PLFs4vir_WsTzcfD7ZE8uO3yX-GCKUk9xZ"))
                .hasValue("https://www.youtube.com/feeds/videos.xml?playlist_id=PLFs4vir_WsTzcfD7ZE8uO3yX-GCKUk9xZ");
        assertThat(links.directFeedUrl("http://www.youtube.com/feeds/videos.xml?channel_id=" + CHANNEL)).hasValue(feed);
        // Ohne Kanal-ID in der Adresse muss die Seite geladen werden
        assertThat(links.directFeedUrl("https://www.youtube.com/@kurzgesagt")).isEmpty();
        assertThat(links.directFeedUrl("https://www.youtube.com/watch?v=h_eoe--f5Jk")).isEmpty();
        assertThat(links.directFeedUrl("https://www.youtube.com/channel/kaputt")).isEmpty();
        assertThat(links.directFeedUrl("https://example.org/channel/" + CHANNEL)).isEmpty();
    }

    @Test
    void channelFeedWithoutShortsUsesTheUulfPlaylist() {
        String feed = links.channelFeed(CHANNEL);
        assertThat(links.isChannelFeed(feed)).isTrue();
        assertThat(links.withoutShorts(feed))
                .isEqualTo("https://www.youtube.com/feeds/videos.xml?playlist_id=UULFsXVk37bltHxD1rDPwtNM8Q");
        String playlist = links.playlistFeed("PLFs4vir_WsTzcfD7ZE8uO3yX-GCKUk9xZ");
        assertThat(links.withoutShorts(playlist)).isEqualTo(playlist);
        assertThat(links.withoutShorts("https://example.org/feed.xml")).isEqualTo("https://example.org/feed.xml");
    }

    @Test
    void findsChannelIdInVideoPage() {
        assertThat(links.channelIdFromHtml("<script>var x = {\"videoId\":\"a\",\"channelId\":\"" + CHANNEL
                + "\",\"title\":\"t\"};</script>")).hasValue(CHANNEL);
        assertThat(links.channelIdFromHtml("<meta itemprop=\"channelId\" content=\"" + CHANNEL + "\">"))
                .hasValue(CHANNEL);
        assertThat(links.channelIdFromHtml("<html>nichts</html>")).isEmpty();
    }

    @Test
    void ownBaseUrlCountsAsYouTubeForTests() {
        YouTubeLinks local = new YouTubeLinks("http://127.0.0.1:5555/");
        assertThat(local.directFeedUrl("http://127.0.0.1:5555/channel/" + CHANNEL))
                .hasValue("http://127.0.0.1:5555/feeds/videos.xml?channel_id=" + CHANNEL);
        assertThat(local.isYouTube("http://127.0.0.1:5556/channel/" + CHANNEL)).isFalse();
    }
}
