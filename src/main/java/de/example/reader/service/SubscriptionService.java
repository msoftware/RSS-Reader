package de.example.reader.service;

import de.example.reader.domain.Feed;
import de.example.reader.repository.ArticleRepository;
import de.example.reader.repository.FeedRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Daten für die Seitenleiste: Abos in Reihenfolge und Ungelesen-Zähler. */
@Service
public class SubscriptionService {

    private final FeedRepository feeds;
    private final ArticleRepository articles;

    public SubscriptionService(FeedRepository feeds, ArticleRepository articles) {
        this.feeds = feeds;
        this.articles = articles;
    }

    @Transactional(readOnly = true)
    public List<Feed> feeds() {
        return feeds.findAllOrdered();
    }

    @Transactional(readOnly = true)
    public UnreadCounts counts() {
        Map<Long, Long> byFeed = new HashMap<>();
        for (Object[] row : articles.countUnreadByFeed()) {
            byFeed.put((Long) row[0], (Long) row[1]);
        }
        Map<Long, Long> byFolder = new HashMap<>();
        long total = 0;
        for (Feed feed : feeds.findAllOrdered()) {
            long count = byFeed.getOrDefault(feed.getId(), 0L);
            total += count;
            if (feed.getFolderId() != null) {
                byFolder.merge(feed.getFolderId(), count, Long::sum);
            }
        }
        return new UnreadCounts(byFeed, byFolder, total, articles.countStarred(), articles.countUnreadPages());
    }
}
