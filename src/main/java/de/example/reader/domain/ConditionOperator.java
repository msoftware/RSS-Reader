package de.example.reader.domain;

/** Operatoren für Regel-Bedingungen (FA-E.2.2). */
public enum ConditionOperator {
    CONTAINS, NOT_CONTAINS, STARTS_WITH, REGEX, EQUALS, OLDER_THAN_DAYS, LONGER_THAN_MINUTES
}
