package de.example.reader.rules;

import de.example.reader.domain.ActionType;
import de.example.reader.domain.MatchMode;
import de.example.reader.domain.Rule;
import de.example.reader.domain.RuleCondition;
import de.example.reader.domain.RuleScope;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/** Eine Regel in ausführbarer Form, unabhängig von der Persistenz. */
public record CompiledRule(
        Long id,
        String name,
        RuleScope scope,
        Long scopeId,
        MatchMode matchMode,
        boolean stopProcessing,
        List<CompiledCondition> conditions,
        List<ActionSpec> actions) {

    /** Eine Aktion mit ihren Parametern. */
    public record ActionSpec(ActionType type, Long saveFolderId, Integer priority) {
    }

    public static CompiledRule of(Rule rule) {
        List<CompiledCondition> conditions = rule.getConditions().stream()
                .map((RuleCondition c) -> CompiledCondition.compile(c.getField(), c.getOperator(), c.getValue()))
                .toList();
        List<ActionSpec> actions = rule.getActions().stream()
                .map(a -> new ActionSpec(a.getType(), a.getSaveFolderId(), a.getPriority()))
                .toList();
        return new CompiledRule(rule.getId(), rule.getName(), rule.getScopeType(), rule.getScopeId(),
                rule.getMatchMode(), rule.isStopProcessing(), conditions, actions);
    }

    public boolean inScope(RuleSubject subject) {
        return switch (scope) {
            case ALL -> true;
            case FOLDER -> Objects.equals(scopeId, subject.folderId());
            case FEED -> Objects.equals(scopeId, subject.feedId());
        };
    }

    /** Geltungsbereich und Bedingungen. Eine Regel ohne Bedingung trifft jeden Artikel im Geltungsbereich. */
    public boolean matches(RuleSubject subject, Instant now) {
        if (!inScope(subject)) {
            return false;
        }
        if (conditions.isEmpty()) {
            return true;
        }
        if (matchMode == MatchMode.ANY) {
            return conditions.stream().anyMatch(c -> c.test(subject, now));
        }
        return conditions.stream().allMatch(c -> c.test(subject, now));
    }
}
