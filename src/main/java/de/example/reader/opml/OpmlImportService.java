package de.example.reader.opml;

import de.example.reader.domain.Feed;
import de.example.reader.domain.FeedFolder;
import de.example.reader.domain.SourceType;
import de.example.reader.fetch.FetchException;
import de.example.reader.fetch.TextUtils;
import de.example.reader.fetch.UrlUtils;
import de.example.reader.process.FeedSettingsCodec;
import de.example.reader.process.ScraperConfig;
import de.example.reader.process.WebFeedParser;
import de.example.reader.repository.FeedFolderRepository;
import de.example.reader.repository.FeedRepository;
import de.example.reader.service.FeedRefreshService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.InputStream;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * OPML-Import (FA-9.1 bis FA-9.4): vorhandene Abos werden übersprungen, vorhandene Ordner
 * wiederverwendet. Der Import selbst ruft keine Feeds ab; das geschieht danach im Hintergrund.
 */
@Service
public class OpmlImportService {

    private final FeedRepository feeds;
    private final FeedFolderRepository folders;
    private final FeedRefreshService refreshService;
    private final FeedSettingsCodec codec;
    private final Clock clock;

    public OpmlImportService(FeedRepository feeds, FeedFolderRepository folders, FeedRefreshService refreshService,
                             FeedSettingsCodec codec, Clock clock) {
        this.feeds = feeds;
        this.folders = folders;
        this.refreshService = refreshService;
        this.codec = codec;
        this.clock = clock;
    }

    @Transactional
    public OpmlImportReport importOpml(InputStream in) {
        List<OpmlParser.Entry> entries = OpmlParser.parse(in);
        Instant now = clock.instant();
        Map<String, FeedFolder> folderCache = new HashMap<>();
        List<String> createdFolders = new ArrayList<>();
        List<OpmlImportReport.Item> skipped = new ArrayList<>();
        List<OpmlImportReport.Item> failed = new ArrayList<>();
        List<Feed> created = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        int position = feeds.maxPosition() + 1;
        int folderPosition = folders.maxPosition() + 1;

        for (OpmlParser.Entry entry : entries) {
            String title = entry.title() == null ? entry.xmlUrl() : entry.title();
            String url;
            try {
                url = UrlUtils.toHttpUri(entry.xmlUrl()).toString();
            } catch (FetchException e) {
                failed.add(new OpmlImportReport.Item(title, entry.xmlUrl(), e.getMessage()));
                continue;
            }
            if (url.length() > 2048) {
                failed.add(new OpmlImportReport.Item(title, url, "Adresse ist zu lang."));
                continue;
            }
            ScraperConfig scraper = entry.scraper();
            if (scraper != null) {
                try {
                    WebFeedParser.validate(scraper);
                } catch (IllegalArgumentException e) {
                    failed.add(new OpmlImportReport.Item(title, url, e.getMessage()));
                    continue;
                }
            }
            if (!seen.add(url) || feeds.existsByFeedUrl(url)) {
                skipped.add(new OpmlImportReport.Item(title, url, "Bereits abonniert"));
                continue;
            }
            FeedFolder folder = null;
            if (entry.folder() != null) {
                String name = TextUtils.limit(entry.folder().strip(), 100);
                String key = name.toLowerCase(Locale.ROOT);
                folder = folderCache.get(key);
                if (folder == null) {
                    folder = folders.findByNameIgnoreCase(name).orElse(null);
                    if (folder == null) {
                        folder = folders.save(new FeedFolder(name, folderPosition++));
                        createdFolders.add(name);
                    }
                    folderCache.put(key, folder);
                }
            }
            Feed feed = new Feed(url, now);
            feed.setTitle(TextUtils.limit(entry.title(), 500));
            String htmlUrl = entry.htmlUrl();
            if (htmlUrl != null && UrlUtils.isHttpUrl(htmlUrl) && htmlUrl.length() <= 2048) {
                feed.setSiteUrl(htmlUrl);
                feed.setFaviconUrl(UrlUtils.faviconFor(htmlUrl));
            }
            if (scraper != null) {
                feed.setSourceType(SourceType.WEB);
                feed.setScraperConfig(codec.writeScraperConfig(scraper));
            }
            feed.setFolder(folder);
            feed.setPosition(position++);
            created.add(feeds.save(feed));
        }

        List<Long> ids = created.stream().map(Feed::getId).toList();
        if (!ids.isEmpty() && TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    refreshService.refreshAsync(ids);
                }
            });
        }
        return new OpmlImportReport(created.size(), createdFolders, skipped, failed);
    }
}
