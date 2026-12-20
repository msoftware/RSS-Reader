package de.example.reader.rules;

import de.example.reader.domain.ActionType;
import de.example.reader.domain.ConditionField;
import de.example.reader.domain.ConditionOperator;
import de.example.reader.domain.MatchMode;
import de.example.reader.domain.RuleScope;

import java.util.List;

/**
 * Eine Regel, wie sie über die API kommt. Beim Anlegen sind leere Felder Standardwerte,
 * beim Ändern (PATCH) bleiben sie unverändert.
 */
public record RuleDefinition(
        String name,
        Boolean enabled,
        RuleScope scopeType,
        Long scopeId,
        MatchMode matchMode,
        Boolean stopProcessing,
        List<Condition> conditions,
        List<Action> actions) {

    public record Condition(ConditionField field, ConditionOperator operator, String value) {
    }

    public record Action(ActionType type, Long saveFolderId, Integer priority) {
    }
}
