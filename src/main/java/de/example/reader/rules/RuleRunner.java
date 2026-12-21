package de.example.reader.rules;

import de.example.reader.domain.Article;
import de.example.reader.domain.Rule;
import de.example.reader.domain.SavedArticle;
import de.example.reader.notify.NotificationRequest;
import de.example.reader.notify.NotificationService;
import de.example.reader.repository.RuleRepository;
import de.example.reader.repository.SaveFolderRepository;
import de.example.reader.repository.SavedArticleRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Wendet die aktiven Regeln beim Abruf auf neue Artikel an (FA-E.2.4). */
@Component
public class RuleRunner {

    private static final Logger log = LoggerFactory.getLogger(RuleRunner.class);

    private final RuleRepository rules;
    private final SaveFolderRepository saveFolders;
    private final SavedArticleRepository savedArticles;
    private final NotificationService notifications;

    public RuleRunner(RuleRepository rules, SaveFolderRepository saveFolders, SavedArticleRepository savedArticles,
                      NotificationService notifications) {
        this.rules = rules;
        this.saveFolders = saveFolders;
        this.savedArticles = savedArticles;
        this.notifications = notifications;
    }

    /** Die eingeschalteten Regeln in ihrer Reihenfolge. */
    @Transactional(readOnly = true)
    public List<CompiledRule> activeRules() {
        List<CompiledRule> result = new ArrayList<>();
        for (Rule rule : rules.findEnabledOrdered()) {
            try {
                result.add(CompiledRule.of(rule));
            } catch (IllegalArgumentException e) {
                log.warn("Regel {} übersprungen: {}", rule.getId(), e.getMessage());
            }
        }
        return result;
    }

    /**
     * Prüft neue Artikel vor dem Speichern und setzt Lesestatus, Stern und Ausblenden.
     * Liefert die Ergebnisse der Artikel, auf die mindestens eine Regel zutraf.
     */
    public Map<Article, RuleOutcome> beforeSave(List<Article> articles, Instant now) {
        return beforeSave(articles, now, Map.of());
    }

    /**
     * Wie oben, mit den vorab eingeholten Antworten auf KI-Bedingungen je GUID (FA-E.2.8). Artikel ohne Antwort
     * gelten für KI-Bedingungen als nicht getroffen.
     */
    public Map<Article, RuleOutcome> beforeSave(List<Article> articles, Instant now,
                                                Map<String, Map<String, Boolean>> aiVerdicts) {
        Map<Article, RuleOutcome> outcomes = new LinkedHashMap<>();
        if (articles.isEmpty()) {
            return outcomes;
        }
        List<CompiledRule> active = activeRules();
        if (active.isEmpty()) {
            return outcomes;
        }
        for (Article article : articles) {
            RuleSubject subject = RuleSubject.of(article).withAiVerdicts(aiVerdicts.get(article.getGuid()));
            RuleOutcome outcome = RuleEngine.evaluate(active, subject, now);
            if (outcome.isEmpty()) {
                continue;
            }
            if (outcome.markRead()) {
                article.markRead(true, now);
            }
            if (outcome.star()) {
                article.star(true, now);
            }
            if (outcome.hide()) {
                article.hide(outcome.hideRuleId());
            }
            outcomes.put(article, outcome);
        }
        return outcomes;
    }

    /** Nach dem Speichern: Artikel in Speicherordner legen und Benachrichtigungen nach dem Commit senden. */
    public void afterSave(Map<Article, RuleOutcome> outcomes, Instant now, boolean notify) {
        List<NotificationRequest> requests = new ArrayList<>();
        outcomes.forEach((article, outcome) -> {
            for (Long folderId : outcome.saveFolderIds()) {
                savedArticles.save(new SavedArticle(saveFolders.getReferenceById(folderId), article, now));
            }
            if (notify) {
                for (RuleOutcome.Notify n : outcome.notifications()) {
                    requests.add(new NotificationRequest(article.getId(), n.ruleId(), n.priority()));
                }
            }
        });
        notifications.enqueueAfterCommit(requests);
    }
}
