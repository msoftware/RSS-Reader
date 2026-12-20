package de.example.reader.web.dto;

import de.example.reader.domain.ActionType;
import de.example.reader.domain.ConditionField;
import de.example.reader.domain.ConditionOperator;
import de.example.reader.domain.MatchMode;
import de.example.reader.domain.Rule;
import de.example.reader.domain.RuleScope;

import java.util.List;

public record RuleDto(
        Long id,
        String name,
        boolean enabled,
        int position,
        RuleScope scopeType,
        Long scopeId,
        MatchMode matchMode,
        boolean stopProcessing,
        List<Condition> conditions,
        List<Action> actions) {

    public record Condition(ConditionField field, ConditionOperator operator, String value) {
    }

    public record Action(ActionType type, Long saveFolderId, Integer priority) {
    }

    public static RuleDto of(Rule rule) {
        return new RuleDto(rule.getId(), rule.getName(), rule.isEnabled(), rule.getPosition(), rule.getScopeType(),
                rule.getScopeId(), rule.getMatchMode(), rule.isStopProcessing(),
                rule.getConditions().stream().map(c -> new Condition(c.getField(), c.getOperator(), c.getValue()))
                        .toList(),
                rule.getActions().stream().map(a -> new Action(a.getType(), a.getSaveFolderId(), a.getPriority()))
                        .toList());
    }
}
