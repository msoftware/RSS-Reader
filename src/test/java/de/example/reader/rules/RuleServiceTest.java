package de.example.reader.rules;

import de.example.reader.domain.ActionType;
import de.example.reader.domain.Article;
import de.example.reader.domain.ConditionField;
import de.example.reader.domain.ConditionOperator;
import de.example.reader.domain.Feed;
import de.example.reader.domain.FeedFolder;
import de.example.reader.domain.MatchMode;
import de.example.reader.domain.Rule;
import de.example.reader.domain.RuleScope;
import de.example.reader.domain.SaveFolder;
import de.example.reader.service.ApiException;
import de.example.reader.service.ArticlePage;
import de.example.reader.service.ArticleQuery;
import de.example.reader.service.ArticleService;
import de.example.reader.service.FeedFolderService;
import de.example.reader.service.FeedService;
import de.example.reader.service.SaveFolderService;
import de.example.reader.service.SubscriptionService;
import de.example.reader.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RuleServiceTest extends IntegrationTest {

    @Autowired
    RuleService ruleService;
    @Autowired
    FeedService feedService;
    @Autowired
    FeedFolderService feedFolderService;
    @Autowired
    SaveFolderService saveFolderService;
    @Autowired
    ArticleService articleService;
    @Autowired
    SubscriptionService subscriptionService;

    private static RuleDefinition.Condition cond(ConditionField field, ConditionOperator op, String value) {
        return new RuleDefinition.Condition(field, op, value);
    }

    private static RuleDefinition.Action action(ActionType type) {
        return new RuleDefinition.Action(type, null, null);
    }

    private static RuleDefinition rule(String name, List<RuleDefinition.Condition> conditions,
                                       List<RuleDefinition.Action> actions) {
        return new RuleDefinition(name, null, null, null, null, null, conditions, actions);
    }

    private Article byGuid(Feed feed, String guid) {
        return articleRepository.findAll().stream()
                .filter(a -> guid.equals(a.getGuid()) && a.getFeed() != null)
                .findFirst().map(a -> reload(a.getId())).orElseThrow();
    }

    private ArticlePage list(boolean includeHidden) {
        return articleService.list(new ArticleQuery(null, null, null, false, null, false, includeHidden, "newest", null, 50));
    }

    @Test
    void rulesRunOnNewArticles() {
        SaveFolder later = saveFolderService.create("Später lesen");
        ruleService.create(rule("Kernel", List.of(cond(ConditionField.TITLE, ConditionOperator.CONTAINS, "KERNEL")),
                List.of(action(ActionType.STAR), new RuleDefinition.Action(ActionType.SAVE, later.getId(), null))));
        ruleService.create(rule("Bauen ausblenden",
                List.of(cond(ConditionField.CATEGORY, ConditionOperator.EQUALS, "bauen")),
                List.of(action(ActionType.HIDE))));
        serve("/feed", "rss20.xml", "application/rss+xml");
        Feed feed = feedService.subscribe(url("/feed"), null);

        Article kernel = byGuid(feed, "https://blog.example.org/kernel");
        assertThat(kernel.isStarred()).isTrue();
        assertThat(kernel.isHidden()).isFalse();
        assertThat(saveFolderService.articleCounts()).containsEntry(later.getId(), 1L);

        Article haus = byGuid(feed, "blog-1");
        assertThat(haus.isHidden()).isTrue();
        assertThat(haus.isRead()).isFalse();
        assertThat(haus.getCategoryList()).containsExactly("Bauen", "3D-Druck");

        // Ausgeblendete zählen nicht als ungelesen und erscheinen nur mit includeHidden
        assertThat(subscriptionService.counts().total()).isEqualTo(1);
        assertThat(list(false).rows()).extracting(r -> r.id()).containsExactly(kernel.getId());
        assertThat(list(true).rows()).hasSize(2);
        assertThat(list(true).rows()).filteredOn(r -> r.hidden()).extracting(r -> r.id()).containsExactly(haus.getId());
    }

    @Test
    void stopProcessingSkipsLaterRules() {
        ruleService.create(new RuleDefinition("Erst", null, null, null, null, true, List.of(),
                List.of(action(ActionType.STAR))));
        ruleService.create(rule("Danach", List.of(), List.of(action(ActionType.MARK_READ))));
        serve("/feed", "rss20.xml", "application/rss+xml");
        Feed feed = feedService.subscribe(url("/feed"), null);
        Article haus = byGuid(feed, "blog-1");
        assertThat(haus.isStarred()).isTrue();
        assertThat(haus.isRead()).isFalse();
    }

    @Test
    void disabledRulesAreIgnored() {
        ruleService.create(new RuleDefinition("Aus", false, null, null, null, null, List.of(),
                List.of(action(ActionType.STAR))));
        serve("/feed", "rss20.xml", "application/rss+xml");
        Feed feed = feedService.subscribe(url("/feed"), null);
        assertThat(byGuid(feed, "blog-1").isStarred()).isFalse();
    }

    @Test
    void validatesRules() {
        assertThatThrownBy(() -> ruleService.create(rule(" ", List.of(), List.of(action(ActionType.STAR)))))
                .isInstanceOf(ApiException.class).hasMessageContaining("Namen");
        assertThatThrownBy(() -> ruleService.create(rule("Ohne Aktion", List.of(), List.of())))
                .hasMessageContaining("Aktion");
        assertThatThrownBy(() -> ruleService.create(rule("Regex",
                List.of(cond(ConditionField.TITLE, ConditionOperator.REGEX, "([a-z")), List.of(action(ActionType.STAR)))))
                .hasMessageStartingWith("Ungültiger regulärer Ausdruck");
        assertThatThrownBy(() -> ruleService.create(rule("Ordner", List.of(),
                List.of(new RuleDefinition.Action(ActionType.SAVE, 999_999L, null)))))
                .hasMessageContaining("Speicherordner");
        assertThatThrownBy(() -> ruleService.create(rule("Prio", List.of(),
                List.of(new RuleDefinition.Action(ActionType.NOTIFY, null, 6)))))
                .hasMessageContaining("Priorität");
        assertThatThrownBy(() -> ruleService.create(new RuleDefinition("Abo", null, RuleScope.FEED, 999_999L, null,
                null, List.of(), List.of(action(ActionType.STAR))))).hasMessageContaining("Abo");
        assertThatThrownBy(() -> ruleService.create(new RuleDefinition("Alle", null, RuleScope.ALL, 1L, null,
                null, List.of(), List.of(action(ActionType.STAR))))).hasMessageContaining("scopeId");
        assertThat(ruleService.list()).isEmpty();
    }

    @Test
    void testsDraftAgainstLatestArticles() {
        Feed feed = feed("https://a.example/feed", "A", null);
        article(feed, "Linux 7.0 erschienen", "Neu", java.time.Instant.now());
        article(feed, "Kochen mit Kindern", "Rezepte", java.time.Instant.now());
        RuleTestResult result = ruleService.test(rule("Entwurf",
                List.of(cond(ConditionField.TITLE, ConditionOperator.STARTS_WITH, "linux")),
                List.of(action(ActionType.STAR))));
        assertThat(result.checked()).isEqualTo(2);
        assertThat(result.matches()).extracting(RuleTestResult.Match::title).containsExactly("Linux 7.0 erschienen");
        assertThat(result.matches().getFirst().feedTitle()).isEqualTo("A");
    }

    @Test
    void appliesToExistingArticlesAfterDryRun() {
        FeedFolder folder = folder("Technik");
        Feed inFolder = feed("https://a.example/feed", "A", folder);
        Feed other = feed("https://b.example/feed", "B", null);
        Article match = article(inFolder, "Release 1.0", "x", java.time.Instant.now());
        Article outOfScope = article(other, "Release 2.0", "x", java.time.Instant.now());
        Article noMatch = article(inFolder, "Sonstiges", "x", java.time.Instant.now());
        SaveFolder saved = saveFolderService.create("Releases");
        Rule rule = ruleService.create(new RuleDefinition("Releases", null, RuleScope.FOLDER, folder.getId(),
                MatchMode.ANY, null, List.of(cond(ConditionField.TITLE, ConditionOperator.CONTAINS, "release")),
                List.of(action(ActionType.MARK_READ), action(ActionType.STAR), action(ActionType.HIDE),
                        new RuleDefinition.Action(ActionType.SAVE, saved.getId(), null),
                        action(ActionType.NOTIFY))));

        assertThat(ruleService.apply(rule.getId(), true)).isEqualTo(1);
        assertThat(reload(match.getId()).isRead()).isFalse();

        assertThat(ruleService.apply(rule.getId(), false)).isEqualTo(1);
        Article applied = reload(match.getId());
        assertThat(applied.isRead()).isTrue();
        assertThat(applied.isStarred()).isTrue();
        assertThat(applied.isHidden()).isTrue();
        assertThat(applied.getHiddenByRuleId()).isEqualTo(rule.getId());
        assertThat(saveFolderService.articleCounts()).containsEntry(saved.getId(), 1L);
        assertThat(reload(outOfScope.getId()).isStarred()).isFalse();
        assertThat(reload(noMatch.getId()).isStarred()).isFalse();
        // erneut anwenden ändert nichts und legt nichts doppelt ab
        assertThat(ruleService.apply(rule.getId(), false)).isEqualTo(1);
        assertThat(saveFolderService.articleCounts()).containsEntry(saved.getId(), 1L);
    }

    @Test
    void patchKeepsUnspecifiedFieldsAndReorders() {
        Rule a = ruleService.create(rule("A", List.of(cond(ConditionField.TITLE, ConditionOperator.CONTAINS, "x")),
                List.of(action(ActionType.STAR), action(ActionType.STAR))));
        Rule b = ruleService.create(rule("B", List.of(), List.of(action(ActionType.HIDE))));
        assertThat(a.getActions()).hasSize(1); // doppelte Aktion zusammengefasst

        Rule patched = ruleService.update(a.getId(), new RuleDefinition(null, false, null, null, null, null, null, null));
        assertThat(patched.isEnabled()).isFalse();
        assertThat(patched.getName()).isEqualTo("A");
        assertThat(patched.getConditions()).hasSize(1);

        ruleService.reorder(List.of(b.getId(), a.getId()));
        assertThat(ruleService.list()).extracting(Rule::getName).containsExactly("B", "A");
        assertThatThrownBy(() -> ruleService.reorder(List.of(999_999L))).isInstanceOf(ApiException.class);

        ruleService.delete(a.getId());
        assertThat(ruleService.list()).extracting(Rule::getName).containsExactly("B");
    }

    @Test
    void feedNotifyIsARuleWithoutCondition() {
        Feed feed = feed("https://a.example/feed", "Blog", null);
        ruleService.setFeedNotify(feed.getId(), true);
        ruleService.setFeedNotify(feed.getId(), true);
        assertThat(ruleService.feedsWithNotify()).containsExactly(feed.getId());
        List<Rule> all = ruleService.list();
        assertThat(all).hasSize(1);
        assertThat(all.getFirst().getName()).isEqualTo("Neue Artikel: Blog");
        assertThat(all.getFirst().getConditions()).isEmpty();

        ruleService.setFeedNotify(feed.getId(), false);
        assertThat(ruleService.feedsWithNotify()).isEmpty();
        assertThat(ruleService.list()).isEmpty();
    }

    @Test
    void scopedRulesDisappearWithTheirFeedOrFolder() {
        FeedFolder folder = feedFolderService.create("Technik");
        Feed feed = feed("https://a.example/feed", "Blog", null);
        ruleService.setFeedNotify(feed.getId(), true);
        ruleService.create(new RuleDefinition("Ordner", null, RuleScope.FOLDER, folder.getId(), null, null,
                List.of(), List.of(action(ActionType.STAR))));
        ruleService.create(rule("Global", List.of(), List.of(action(ActionType.STAR))));

        feedService.delete(feed.getId());
        feedFolderService.delete(folder.getId());
        assertThat(ruleService.list()).extracting(Rule::getName).containsExactly("Global");
    }
}
