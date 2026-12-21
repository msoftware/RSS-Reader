package de.example.reader.web;

import de.example.reader.domain.Feed;
import de.example.reader.rules.RuleService;
import de.example.reader.service.FeedRefreshService;
import de.example.reader.service.FeedService;
import de.example.reader.service.FeedSettings;
import de.example.reader.service.FeedSettingsService;
import de.example.reader.service.RefreshOutcome;
import de.example.reader.service.SubscriptionService;
import de.example.reader.service.WebFeedService;
import de.example.reader.web.dto.FeedDto;
import de.example.reader.web.dto.Requests;
import de.example.reader.web.dto.Responses;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/feeds")
public class FeedController {

    private final FeedService feeds;
    private final FeedRefreshService refresh;
    private final SubscriptionService subscriptions;
    private final RuleService rules;
    private final FeedSettingsService settings;
    private final WebFeedService webFeeds;

    public FeedController(FeedService feeds, FeedRefreshService refresh, SubscriptionService subscriptions,
                          RuleService rules, FeedSettingsService settings, WebFeedService webFeeds) {
        this.feeds = feeds;
        this.refresh = refresh;
        this.subscriptions = subscriptions;
        this.rules = rules;
        this.settings = settings;
        this.webFeeds = webFeeds;
    }

    /**
     * Abo anlegen (FA-1.1 bis FA-1.3). Bei mehreren gefundenen Feeds: 409 mit {@code candidates}.
     * Mit {@code scraper} entsteht ein Web-Feed (FA-E.5.1).
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public FeedDto create(@Valid @RequestBody Requests.CreateFeed request) {
        if (request.scraper() != null) {
            return toDto(webFeeds.subscribe(request.url(), request.folderId(), request.scraper()));
        }
        return toDto(feeds.subscribe(request.url(), request.folderId(), Boolean.TRUE.equals(request.excludeShorts())));
    }

    /** Vorschau eines Web-Feeds aus URL und Selektoren (FA-E.5.2). */
    @PostMapping("/web-preview")
    public WebFeedService.Preview webPreview(@Valid @RequestBody Requests.WebPreview request) {
        return webFeeds.preview(request.url(), request.scraper());
    }

    @GetMapping("/{id}/settings")
    public FeedSettings settings(@PathVariable Long id) {
        return settings.get(id);
    }

    @PutMapping("/{id}/settings")
    public FeedSettings updateSettings(@PathVariable Long id, @RequestBody FeedSettings request) {
        return settings.update(id, request);
    }

    /** Vorher und Nachher für den neuesten Artikel mit einem Entwurf der Einstellungen (FA-E.6.4). */
    @PostMapping("/{id}/settings/preview")
    public FeedSettingsService.Preview previewSettings(@PathVariable Long id, @RequestBody FeedSettings request) {
        return settings.preview(id, request);
    }

    /** Einstellungen auf die gespeicherten Artikel anwenden (FA-E.6.4). */
    @PostMapping("/{id}/reprocess")
    public Map<String, Integer> reprocess(@PathVariable Long id) {
        return Map.of("processed", settings.reprocess(id));
    }

    @GetMapping("/{id}")
    public FeedDto get(@PathVariable Long id) {
        return toDto(feeds.get(id));
    }

    /** Ändert {@code customTitle} und {@code folderId} ({@code null} = ohne Ordner). */
    @PatchMapping("/{id}")
    public FeedDto update(@PathVariable Long id, @RequestBody Map<String, Object> changes) {
        return toDto(feeds.update(id, changes));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        feeds.delete(id);
    }

    @PostMapping("/{id}/refresh")
    public Responses.Refresh refresh(@PathVariable Long id) {
        RefreshOutcome outcome = refresh.refresh(id);
        return new Responses.Refresh(id, outcome.status(), outcome.newArticles(), outcome.error(), toDto(feeds.get(id)));
    }

    @PostMapping("/refresh")
    public ResponseEntity<Void> refreshAll() {
        refresh.refreshAllAsync();
        return ResponseEntity.accepted().build();
    }

    /** Neue Reihenfolge der Abos (FA-1.6). */
    @PutMapping("/order")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reorder(@Valid @RequestBody Requests.Ids request) {
        feeds.reorder(request.ids());
    }

    /** „Bei neuen Artikeln benachrichtigen“ ein- und ausschalten (FA-E.3.7). */
    @PutMapping("/{id}/notify")
    public FeedDto enableNotify(@PathVariable Long id) {
        rules.setFeedNotify(id, true);
        return toDto(feeds.get(id));
    }

    @DeleteMapping("/{id}/notify")
    public FeedDto disableNotify(@PathVariable Long id) {
        rules.setFeedNotify(id, false);
        return toDto(feeds.get(id));
    }

    private FeedDto toDto(Feed feed) {
        return FeedDto.of(feed, subscriptions.counts().feeds().getOrDefault(feed.getId(), 0L),
                rules.feedsWithNotify().contains(feed.getId()));
    }
}
