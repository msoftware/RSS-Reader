package de.example.reader.rules;

import de.example.reader.ai.AiConditionService;
import de.example.reader.domain.ActionType;
import de.example.reader.domain.Article;
import de.example.reader.domain.Feed;
import de.example.reader.domain.MatchMode;
import de.example.reader.domain.Rule;
import de.example.reader.domain.RuleAction;
import de.example.reader.domain.RuleCondition;
import de.example.reader.domain.RuleScope;
import de.example.reader.repository.ArticleRepository;
import de.example.reader.repository.FeedFolderRepository;
import de.example.reader.repository.FeedRepository;
import de.example.reader.repository.RuleRepository;
import de.example.reader.repository.SaveFolderRepository;
import de.example.reader.repository.SavedArticleRepository;
import de.example.reader.search.IndexSyncService;
import de.example.reader.service.ApiException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Regeln verwalten, testen und auf vorhandene Artikel anwenden (Abschnitt 10.2). */
@Service
public class RuleService {

    public static final int TEST_SAMPLE = 500;
    public static final int MAX_CONDITIONS = 20;
    public static final int MAX_ACTIONS = 10;
    /** Höchstzahl der Artikel, die „Testen“ und „Auf vorhandene anwenden“ dem Modell vorlegen (FA-E.2.8). */
    public static final int MAX_AI_ARTICLES = 100;
    private static final int BATCH = 500;
    private static final int CHUNK = 1000;

    private final RuleRepository rules;
    private final FeedRepository feeds;
    private final FeedFolderRepository feedFolders;
    private final SaveFolderRepository saveFolders;
    private final ArticleRepository articles;
    private final SavedArticleRepository savedArticles;
    private final IndexSyncService indexSync;
    private final AiConditionService aiConditions;
    private final Clock clock;

    @PersistenceContext
    private EntityManager em;

    public RuleService(RuleRepository rules, FeedRepository feeds, FeedFolderRepository feedFolders,
                       SaveFolderRepository saveFolders, ArticleRepository articles,
                       SavedArticleRepository savedArticles, IndexSyncService indexSync,
                       AiConditionService aiConditions, Clock clock) {
        this.rules = rules;
        this.feeds = feeds;
        this.feedFolders = feedFolders;
        this.saveFolders = saveFolders;
        this.articles = articles;
        this.savedArticles = savedArticles;
        this.indexSync = indexSync;
        this.aiConditions = aiConditions;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<Rule> list() {
        List<Rule> all = rules.findAllOrdered();
        all.forEach(RuleService::initialize);
        return all;
    }

    @Transactional(readOnly = true)
    public Rule get(Long id) {
        return initialize(find(id));
    }

    @Transactional
    public Rule create(RuleDefinition definition) {
        RuleDefinition complete = withDefaults(definition);
        validate(complete);
        Rule rule = new Rule(complete.name().strip());
        rule.setPosition(rules.maxPosition() + 1);
        applyDefinition(rule, complete);
        return initialize(rules.save(rule));
    }

    /** PATCH: nicht angegebene Felder bleiben, angegebene Listen ersetzen die bisherigen. */
    @Transactional
    public Rule update(Long id, RuleDefinition patch) {
        Rule rule = find(id);
        RuleDefinition current = toDefinition(rule);
        RuleScope scope = patch.scopeType() != null ? patch.scopeType() : current.scopeType();
        RuleDefinition merged = new RuleDefinition(
                patch.name() != null ? patch.name() : current.name(),
                patch.enabled() != null ? patch.enabled() : current.enabled(),
                scope,
                patch.scopeType() != null || patch.scopeId() != null ? patch.scopeId() : current.scopeId(),
                patch.matchMode() != null ? patch.matchMode() : current.matchMode(),
                patch.stopProcessing() != null ? patch.stopProcessing() : current.stopProcessing(),
                patch.conditions() != null ? patch.conditions() : current.conditions(),
                patch.actions() != null ? patch.actions() : current.actions());
        validate(merged);
        rule.setName(merged.name().strip());
        applyDefinition(rule, merged);
        rules.flush();
        return initialize(rule);
    }

    @Transactional
    public void delete(Long id) {
        rules.delete(find(id));
    }

    /** Neue Reihenfolge (FA-E.2.1). Nicht genannte Regeln kommen ans Ende. */
    @Transactional
    public void reorder(List<Long> ids) {
        Map<Long, Rule> byId = new HashMap<>();
        rules.findAllOrdered().forEach(r -> byId.put(r.getId(), r));
        if (!byId.keySet().containsAll(ids)) {
            throw ApiException.notFound("Mindestens eine Regel wurde nicht gefunden.");
        }
        int position = 0;
        Set<Long> seen = new HashSet<>();
        for (Long id : ids) {
            if (seen.add(id)) {
                byId.get(id).setPosition(position++);
            }
        }
        for (Rule rule : rules.findAllOrdered()) {
            if (!seen.contains(rule.getId())) {
                rule.setPosition(position++);
            }
        }
    }

    /** „Testen“ für eine gespeicherte Regel (FA-E.2.6). */
    @Transactional(readOnly = true)
    public RuleTestResult test(Long id) {
        return test(compile(find(id)));
    }

    /** „Testen“ für einen Entwurf aus dem Regel-Editor, ohne ihn zu speichern. */
    @Transactional(readOnly = true)
    public RuleTestResult test(RuleDefinition draft) {
        RuleDefinition complete = withDefaults(draft);
        validate(complete);
        Rule transientRule = new Rule(complete.name().strip());
        applyDefinition(transientRule, complete);
        return test(compile(transientRule));
    }

    /**
     * „Auf vorhandene anwenden“ (FA-E.2.6): führt die Aktionen außer Benachrichtigungen für alle
     * passenden Artikel aus. Mit {@code dryRun} wird nur gezählt, für die Rückfrage im Editor. Regeln mit
     * KI-Bedingung gelten nur für die neuesten 500 Artikel, weil jeder Artikel eine Frage an das Modell kostet.
     *
     * @return Anzahl der Artikel, auf die die Regel zutrifft
     */
    @Transactional
    public int apply(Long id, boolean dryRun) {
        CompiledRule rule = compile(find(id));
        Instant now = clock.instant();
        List<Long> matched = new ArrayList<>();
        long after = 0;
        if (rule.hasAi()) {
            List<Article> sample = articles.findLatest(Limit.of(TEST_SAMPLE));
            List<RuleSubject> subjects = sample.stream().map(RuleSubject::of).toList();
            aiConditions.resolve(List.of(rule), subjects, now, MAX_AI_ARTICLES);
            for (int i = 0; i < sample.size(); i++) {
                if (rule.matches(subjects.get(i), now)) {
                    matched.add(sample.get(i).getId());
                }
            }
        } else {
            while (true) {
                List<Article> batch = articles.findBatchAfter(after, Limit.of(BATCH));
                if (batch.isEmpty()) {
                    break;
                }
                for (Article article : batch) {
                    if (rule.matches(RuleSubject.of(article), now)) {
                        matched.add(article.getId());
                    }
                }
                after = batch.getLast().getId();
                em.clear();
            }
        }
        if (dryRun || matched.isEmpty()) {
            return matched.size();
        }
        for (int i = 0; i < matched.size(); i += CHUNK) {
            List<Long> chunk = matched.subList(i, Math.min(matched.size(), i + CHUNK));
            for (CompiledRule.ActionSpec action : rule.actions()) {
                switch (action.type()) {
                    case MARK_READ -> articles.markReadByIds(chunk, now);
                    case STAR -> articles.starByIds(chunk, now);
                    case HIDE -> articles.hideByIds(chunk, rule.id());
                    case SAVE -> savedArticles.saveAll(action.saveFolderId(), chunk, now);
                    case NOTIFY -> {
                        // Keine Benachrichtigungen für vorhandene Artikel
                    }
                }
            }
        }
        indexSync.reindexAfterCommit(matched);
        return matched.size();
    }

    /** IDs der Abos mit „Bei neuen Artikeln benachrichtigen“ (FA-E.3.7). */
    @Transactional(readOnly = true)
    public Set<Long> feedsWithNotify() {
        Set<Long> result = new HashSet<>();
        for (Rule rule : rules.findAllOrdered()) {
            if (rule.isEnabled() && rule.getScopeType() == RuleScope.FEED && isFeedNotifyRule(rule)) {
                result.add(rule.getScopeId());
            }
        }
        return result;
    }

    /**
     * Schaltet „Bei neuen Artikeln benachrichtigen“ für ein Abo (FA-E.3.7). Intern ist das eine Regel
     * ohne Bedingung für dieses Abo mit der Aktion „Benachrichtigung senden“.
     */
    @Transactional
    public void setFeedNotify(Long feedId, boolean enabled) {
        Feed feed = feeds.findById(feedId).orElseThrow(() -> ApiException.notFound("Abo nicht gefunden."));
        List<Rule> existing = rules.findByScope(RuleScope.FEED, feedId).stream()
                .filter(RuleService::isFeedNotifyRule)
                .toList();
        if (enabled) {
            if (existing.isEmpty()) {
                Rule rule = new Rule(limit("Neue Artikel: " + feed.getDisplayTitle(), 100));
                rule.setPosition(rules.maxPosition() + 1);
                rule.setScopeType(RuleScope.FEED);
                rule.setScopeId(feedId);
                rule.replaceActions(List.of(new RuleAction(ActionType.NOTIFY, null, null)));
                rules.save(rule);
            } else {
                existing.forEach(r -> r.setEnabled(true));
            }
        } else {
            rules.deleteAll(existing);
        }
    }

    private RuleTestResult test(CompiledRule rule) {
        Instant now = clock.instant();
        List<Article> sample = articles.findLatest(Limit.of(TEST_SAMPLE));
        List<RuleSubject> subjects = sample.stream().map(RuleSubject::of).toList();
        RuleTestResult.AiCheck ai = null;
        if (rule.hasAi()) {
            AiConditionService.Result r = aiConditions.resolve(List.of(rule), subjects, now, MAX_AI_ARTICLES);
            ai = new RuleTestResult.AiCheck(r.checked(), r.unchecked(), r.problem());
        }
        List<RuleTestResult.Match> matches = new ArrayList<>();
        for (int i = 0; i < sample.size(); i++) {
            Article article = sample.get(i);
            if (rule.matches(subjects.get(i), now)) {
                matches.add(new RuleTestResult.Match(article.getId(), article.getFeedTitle(), article.getTitle(),
                        article.getLink(), article.getPublishedAt()));
            }
        }
        return new RuleTestResult(sample.size(), matches, ai);
    }

    private static boolean isFeedNotifyRule(Rule rule) {
        return rule.getConditions().isEmpty() && rule.getActions().size() == 1
                && rule.getActions().getFirst().getType() == ActionType.NOTIFY;
    }

    private Rule find(Long id) {
        return rules.findById(id).orElseThrow(() -> ApiException.notFound("Regel nicht gefunden."));
    }

    private static Rule initialize(Rule rule) {
        rule.getConditions().size();
        rule.getActions().size();
        return rule;
    }

    private static CompiledRule compile(Rule rule) {
        try {
            return CompiledRule.of(rule);
        } catch (IllegalArgumentException e) {
            throw ApiException.badRequest(e.getMessage());
        }
    }

    private static RuleDefinition withDefaults(RuleDefinition d) {
        return new RuleDefinition(
                d.name(),
                d.enabled() == null || d.enabled(),
                d.scopeType() == null ? RuleScope.ALL : d.scopeType(),
                d.scopeId(),
                d.matchMode() == null ? MatchMode.ALL : d.matchMode(),
                d.stopProcessing() != null && d.stopProcessing(),
                d.conditions() == null ? List.of() : d.conditions(),
                d.actions() == null ? List.of() : d.actions());
    }

    private static RuleDefinition toDefinition(Rule rule) {
        return new RuleDefinition(rule.getName(), rule.isEnabled(), rule.getScopeType(), rule.getScopeId(),
                rule.getMatchMode(), rule.isStopProcessing(),
                rule.getConditions().stream()
                        .map(c -> new RuleDefinition.Condition(c.getField(), c.getOperator(), c.getValue()))
                        .toList(),
                rule.getActions().stream()
                        .map(a -> new RuleDefinition.Action(a.getType(), a.getSaveFolderId(), a.getPriority()))
                        .toList());
    }

    private void validate(RuleDefinition d) {
        if (d.name() == null || d.name().isBlank()) {
            throw ApiException.badRequest("Bitte einen Namen angeben.");
        }
        if (d.name().strip().length() > 100) {
            throw ApiException.badRequest("Der Name darf höchstens 100 Zeichen lang sein.");
        }
        switch (d.scopeType()) {
            case ALL -> {
                if (d.scopeId() != null) {
                    throw ApiException.badRequest("scopeId ist nur für Feed-Ordner und Abos erlaubt.");
                }
            }
            case FOLDER -> {
                if (d.scopeId() == null || !feedFolders.existsById(d.scopeId())) {
                    throw ApiException.badRequest("Bitte einen vorhandenen Feed-Ordner wählen.");
                }
            }
            case FEED -> {
                if (d.scopeId() == null || !feeds.existsById(d.scopeId())) {
                    throw ApiException.badRequest("Bitte ein vorhandenes Abo wählen.");
                }
            }
        }
        if (d.conditions().size() > MAX_CONDITIONS) {
            throw ApiException.badRequest("Höchstens " + MAX_CONDITIONS + " Bedingungen je Regel.");
        }
        for (RuleDefinition.Condition c : d.conditions()) {
            if (c == null) {
                throw ApiException.badRequest("Leere Bedingung.");
            }
            try {
                CompiledCondition.compile(c.field(), c.operator(), c.value());
            } catch (IllegalArgumentException e) {
                throw ApiException.badRequest(e.getMessage());
            }
        }
        if (d.actions().isEmpty()) {
            throw ApiException.badRequest("Bitte mindestens eine Aktion wählen.");
        }
        if (d.actions().size() > MAX_ACTIONS) {
            throw ApiException.badRequest("Höchstens " + MAX_ACTIONS + " Aktionen je Regel.");
        }
        for (RuleDefinition.Action a : d.actions()) {
            if (a == null || a.type() == null) {
                throw ApiException.badRequest("Jede Aktion braucht einen Typ.");
            }
            if (a.type() == ActionType.SAVE
                    && (a.saveFolderId() == null || !saveFolders.existsById(a.saveFolderId()))) {
                throw ApiException.badRequest("Bitte einen vorhandenen Speicherordner wählen.");
            }
            if (a.type() == ActionType.NOTIFY && a.priority() != null && (a.priority() < 1 || a.priority() > 5)) {
                throw ApiException.badRequest("Die Priorität muss zwischen 1 und 5 liegen.");
            }
        }
    }

    private static void applyDefinition(Rule rule, RuleDefinition d) {
        rule.setEnabled(d.enabled());
        rule.setScopeType(d.scopeType());
        rule.setScopeId(d.scopeType() == RuleScope.ALL ? null : d.scopeId());
        rule.setMatchMode(d.matchMode());
        rule.setStopProcessing(d.stopProcessing());
        rule.replaceConditions(d.conditions().stream()
                .map(c -> new RuleCondition(c.field(), c.operator(), c.value().strip()))
                .toList());
        // Doppelte Aktionen zusammenfassen; nur SAVE darf mehrfach vorkommen (verschiedene Ordner)
        Set<Object> seen = new LinkedHashSet<>();
        List<RuleAction> actions = new ArrayList<>();
        for (RuleDefinition.Action a : d.actions()) {
            Object key = a.type() == ActionType.SAVE ? a.saveFolderId() : a.type();
            if (seen.add(key)) {
                actions.add(new RuleAction(a.type(),
                        a.type() == ActionType.SAVE ? a.saveFolderId() : null,
                        a.type() == ActionType.NOTIFY ? a.priority() : null));
            }
        }
        rule.replaceActions(actions);
    }

    private static String limit(String text, int max) {
        return Objects.requireNonNull(text).length() <= max ? text : text.substring(0, max);
    }
}
