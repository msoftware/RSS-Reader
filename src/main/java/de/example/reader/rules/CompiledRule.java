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

    public boolean hasAi() {
        return conditions.stream().anyMatch(CompiledCondition::isAi);
    }

    /**
     * KI-Bedingungen, deren Antwort darüber entscheidet, ob die Regel zutrifft (FA-E.2.8): Erst die anderen
     * Bedingungen; nur wenn sie das Ergebnis offenlassen, muss das Modell gefragt werden.
     */
    public List<CompiledCondition> openAiConditions(RuleSubject subject, Instant now) {
        if (!hasAi() || !inScope(subject)) {
            return List.of();
        }
        List<CompiledCondition> ai = conditions.stream().filter(CompiledCondition::isAi).toList();
        List<CompiledCondition> others = conditions.stream().filter(c -> !c.isAi()).toList();
        boolean open = matchMode == MatchMode.ANY
                ? others.stream().noneMatch(c -> c.test(subject, now))
                : others.stream().allMatch(c -> c.test(subject, now));
        return open ? ai : List.of();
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
        // KI-Bedingungen zuletzt: Ihre Antwort steht im Subject, die anderen entscheiden oft schon vorher
        List<CompiledCondition> ordered = conditions.stream()
                .sorted((a, b) -> Boolean.compare(a.isAi(), b.isAi())).toList();
        if (matchMode == MatchMode.ANY) {
            return ordered.stream().anyMatch(c -> c.test(subject, now));
        }
        return ordered.stream().allMatch(c -> c.test(subject, now));
    }
}
