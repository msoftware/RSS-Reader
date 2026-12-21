package de.example.reader.domain;

import java.util.EnumSet;
import java.util.Set;

import static de.example.reader.domain.ConditionOperator.CONTAINS;
import static de.example.reader.domain.ConditionOperator.EQUALS;
import static de.example.reader.domain.ConditionOperator.LONGER_THAN_MINUTES;
import static de.example.reader.domain.ConditionOperator.MATCHES;
import static de.example.reader.domain.ConditionOperator.NOT_CONTAINS;
import static de.example.reader.domain.ConditionOperator.OLDER_THAN_DAYS;
import static de.example.reader.domain.ConditionOperator.REGEX;
import static de.example.reader.domain.ConditionOperator.STARTS_WITH;

/** Felder für Regel-Bedingungen mit den jeweils erlaubten Operatoren (FA-E.2.2). */
public enum ConditionField {
    TITLE(EnumSet.of(CONTAINS, NOT_CONTAINS, STARTS_WITH, REGEX)),
    CONTENT(EnumSet.of(CONTAINS, NOT_CONTAINS, STARTS_WITH, REGEX)),
    SUMMARY(EnumSet.of(CONTAINS, NOT_CONTAINS, STARTS_WITH, REGEX)),
    AUTHOR(EnumSet.of(CONTAINS, NOT_CONTAINS, STARTS_WITH, REGEX)),
    LINK(EnumSet.of(CONTAINS, NOT_CONTAINS, REGEX)),
    CATEGORY(EnumSet.of(EQUALS, CONTAINS)),
    PUBLISHED(EnumSet.of(OLDER_THAN_DAYS)),
    /** Geschätzte Lesezeit (FA-E.7.4). */
    READING_TIME(EnumSet.of(LONGER_THAN_MINUTES)),
    /** KI-Bedingung in normaler Sprache (FA-K.11, FA-E.2.8); wird nach allen anderen Bedingungen geprüft. */
    AI(EnumSet.of(MATCHES));

    private final Set<ConditionOperator> operators;

    ConditionField(Set<ConditionOperator> operators) {
        this.operators = operators;
    }

    public Set<ConditionOperator> operators() {
        return operators;
    }
}
