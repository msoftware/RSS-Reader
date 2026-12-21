package de.example.reader.web;

import de.example.reader.service.FeedStatsService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Feed-Statistiken (Abschnitt 10.8). */
@RestController
@RequestMapping("/api/stats")
public class StatsController {

    private final FeedStatsService stats;

    public StatsController(FeedStatsService stats) {
        this.stats = stats;
    }

    @GetMapping("/feeds")
    public List<FeedStatsService.FeedStat> feeds() {
        return stats.feeds();
    }

    @GetMapping("/daily")
    public List<FeedStatsService.DailyCount> daily(@RequestParam(required = false) Integer days,
                                                   @RequestParam(required = false) Long feedFolderId) {
        return stats.daily(days, feedFolderId);
    }
}
