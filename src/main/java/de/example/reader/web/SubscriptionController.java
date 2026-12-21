package de.example.reader.web;

import de.example.reader.domain.Feed;
import de.example.reader.domain.FeedFolder;
import de.example.reader.rules.RuleService;
import de.example.reader.service.FeedFolderService;
import de.example.reader.service.SaveFolderService;
import de.example.reader.service.SubscriptionService;
import de.example.reader.service.UnreadCounts;
import de.example.reader.web.dto.CountsDto;
import de.example.reader.web.dto.FeedDto;
import de.example.reader.web.dto.FeedFolderDto;
import de.example.reader.web.dto.SaveFolderDto;
import de.example.reader.web.dto.SubscriptionsDto;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api")
public class SubscriptionController {

    private final SubscriptionService subscriptions;
    private final FeedFolderService feedFolders;
    private final SaveFolderService saveFolders;
    private final RuleService rules;

    public SubscriptionController(SubscriptionService subscriptions, FeedFolderService feedFolders,
                                  SaveFolderService saveFolders, RuleService rules) {
        this.subscriptions = subscriptions;
        this.feedFolders = feedFolders;
        this.saveFolders = saveFolders;
        this.rules = rules;
    }

    /** Baum für die Seitenleiste: Speicherordner, Feed-Ordner mit Abos, Abos ohne Ordner, Zähler. */
    @GetMapping("/subscriptions")
    public SubscriptionsDto subscriptions() {
        UnreadCounts counts = subscriptions.counts();
        Set<Long> notify = rules.feedsWithNotify();
        Map<Long, List<FeedDto>> byFolder = new LinkedHashMap<>();
        List<FeedDto> withoutFolder = new ArrayList<>();
        for (Feed feed : subscriptions.feeds()) {
            FeedDto dto = FeedDto.of(feed, counts.feeds().getOrDefault(feed.getId(), 0L), notify.contains(feed.getId()));
            if (feed.getFolderId() == null) {
                withoutFolder.add(dto);
            } else {
                byFolder.computeIfAbsent(feed.getFolderId(), k -> new ArrayList<>()).add(dto);
            }
        }
        List<FeedFolderDto> folders = new ArrayList<>();
        for (FeedFolder folder : feedFolders.list()) {
            folders.add(new FeedFolderDto(folder.getId(), folder.getName(), folder.getPosition(),
                    counts.folders().getOrDefault(folder.getId(), 0L),
                    byFolder.getOrDefault(folder.getId(), List.of())));
        }
        Map<Long, Long> saved = saveFolders.articleCounts();
        List<SaveFolderDto> saveFolderDtos = saveFolders.list().stream()
                .map(f -> SaveFolderDto.of(f, saved.getOrDefault(f.getId(), 0L)))
                .toList();
        return new SubscriptionsDto(counts.total(), counts.starred(), counts.pages(), saveFolderDtos, folders,
                withoutFolder);
    }

    @GetMapping("/counts")
    public CountsDto counts() {
        UnreadCounts counts = subscriptions.counts();
        return new CountsDto(counts.total(), counts.starred(), counts.pages(), counts.feeds(), counts.folders());
    }
}
