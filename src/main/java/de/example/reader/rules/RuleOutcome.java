package de.example.reader.rules;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Was die Regeln für einen Artikel entschieden haben. */
public final class RuleOutcome {

    /** Eine Benachrichtigung, ausgelöst von einer Regel. */
    public record Notify(Long ruleId, Integer priority) {
    }

    private boolean markRead;
    private boolean star;
    private Long hideRuleId;
    private boolean hide;
    private final Set<Long> saveFolderIds = new LinkedHashSet<>();
    private final List<Notify> notifications = new ArrayList<>();
    private final List<Long> matchedRuleIds = new ArrayList<>();

    void apply(CompiledRule rule) {
        matchedRuleIds.add(rule.id());
        boolean notified = false;
        for (CompiledRule.ActionSpec action : rule.actions()) {
            switch (action.type()) {
                case MARK_READ -> markRead = true;
                case STAR -> star = true;
                case HIDE -> {
                    if (!hide) {
                        hide = true;
                        hideRuleId = rule.id();
                    }
                }
                case SAVE -> saveFolderIds.add(action.saveFolderId());
                case NOTIFY -> {
                    // Eine Benachrichtigung je Regel und Artikel
                    if (!notified) {
                        notifications.add(new Notify(rule.id(), action.priority()));
                        notified = true;
                    }
                }
            }
        }
    }

    public boolean isEmpty() {
        return matchedRuleIds.isEmpty();
    }

    public boolean markRead() {
        return markRead;
    }

    public boolean star() {
        return star;
    }

    public boolean hide() {
        return hide;
    }

    public Long hideRuleId() {
        return hideRuleId;
    }

    public Set<Long> saveFolderIds() {
        return saveFolderIds;
    }

    public List<Notify> notifications() {
        return notifications;
    }

    public List<Long> matchedRuleIds() {
        return matchedRuleIds;
    }
}
