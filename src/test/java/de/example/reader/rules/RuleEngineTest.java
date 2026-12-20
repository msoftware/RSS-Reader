package de.example.reader.rules;

import de.example.reader.domain.ActionType;
import de.example.reader.domain.ConditionField;
import de.example.reader.domain.ConditionOperator;
import de.example.reader.domain.MatchMode;
import de.example.reader.domain.RuleScope;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static de.example.reader.domain.ConditionField.AUTHOR;
import static de.example.reader.domain.ConditionField.CATEGORY;
import static de.example.reader.domain.ConditionField.TITLE;
import static de.example.reader.domain.ConditionOperator.CONTAINS;
import static de.example.reader.domain.ConditionOperator.REGEX;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RuleEngineTest {

    private static final Instant NOW = Instant.parse("2026-12-20T12:00:00Z");

    private static RuleSubject subject() {
        return new RuleSubject(7L, 3L, "Release: Linux Kernel 7.0", "<p>Der neue <b>Kernel</b> bringt Rust.</p>",
                "Der neue Kernel bringt Rust.", "Linus T.", "https://example.org/kernel?id=7",
                List.of("Linux", "Open Source"), NOW.minus(Duration.ofDays(5)));
    }

    private static boolean test(ConditionField field, ConditionOperator operator, String value) {
        return CompiledCondition.compile(field, operator, value).test(subject(), NOW);
    }

    @ParameterizedTest
    @CsvSource({
            // Feld, Operator, Wert, Ergebnis
            "TITLE, CONTAINS, release, true",
            "TITLE, CONTAINS, windows, false",
            "TITLE, NOT_CONTAINS, windows, true",
            "TITLE, NOT_CONTAINS, KERNEL, false",
            "TITLE, STARTS_WITH, RELEASE:, true",
            "TITLE, STARTS_WITH, linux, false",
            "TITLE, REGEX, 'kernel \\d+\\.\\d', true",
            "TITLE, REGEX, '^linux', false",
            "CONTENT, CONTAINS, 'neue kernel', true",
            "CONTENT, CONTAINS, '<b>', false",
            "CONTENT, STARTS_WITH, 'der neue', true",
            "SUMMARY, CONTAINS, rust, true",
            "SUMMARY, REGEX, 'r[a-z]st', true",
            "AUTHOR, CONTAINS, linus, true",
            "AUTHOR, STARTS_WITH, 'linus t', true",
            "AUTHOR, NOT_CONTAINS, linus, false",
            "LINK, CONTAINS, example.org/kernel, true",
            "LINK, NOT_CONTAINS, example.com, true",
            "LINK, REGEX, 'id=\\d+$', true",
            "CATEGORY, EQUALS, linux, true",
            "CATEGORY, EQUALS, open, false",
            "CATEGORY, CONTAINS, open, true",
            "CATEGORY, CONTAINS, windows, false",
            "PUBLISHED, OLDER_THAN_DAYS, 3, true",
            "PUBLISHED, OLDER_THAN_DAYS, 7, false",
    })
    void everyFieldAndOperator(ConditionField field, ConditionOperator operator, String value, boolean expected) {
        assertThat(test(field, operator, value)).isEqualTo(expected);
    }

    @Test
    void missingFieldsOnlyMatchNotContains() {
        RuleSubject empty = new RuleSubject(1L, null, null, null, null, null, null, null, NOW);
        assertThat(CompiledCondition.compile(AUTHOR, CONTAINS, "x").test(empty, NOW)).isFalse();
        assertThat(CompiledCondition.compile(AUTHOR, ConditionOperator.NOT_CONTAINS, "x").test(empty, NOW)).isTrue();
        assertThat(CompiledCondition.compile(AUTHOR, REGEX, ".*").test(empty, NOW)).isFalse();
        assertThat(CompiledCondition.compile(CATEGORY, CONTAINS, "x").test(empty, NOW)).isFalse();
    }

    @Test
    void rejectsInvalidConditions() {
        assertThatThrownBy(() -> CompiledCondition.compile(TITLE, REGEX, "(unclosed"))
                .hasMessageStartingWith("Ungültiger regulärer Ausdruck");
        assertThatThrownBy(() -> CompiledCondition.compile(TITLE, ConditionOperator.EQUALS, "x"))
                .hasMessageContaining("passt nicht");
        assertThatThrownBy(() -> CompiledCondition.compile(ConditionField.LINK, ConditionOperator.STARTS_WITH, "x"))
                .hasMessageContaining("passt nicht");
        assertThatThrownBy(() -> CompiledCondition.compile(TITLE, CONTAINS, " "))
                .hasMessageContaining("Wert");
        assertThatThrownBy(() -> CompiledCondition.compile(ConditionField.PUBLISHED,
                ConditionOperator.OLDER_THAN_DAYS, "0")).hasMessageContaining("Tage");
        assertThatThrownBy(() -> CompiledCondition.compile(TITLE, CONTAINS, "x".repeat(501)))
                .hasMessageContaining("500");
        // Rückverweise kennt RE2 nicht, weil sie keine lineare Laufzeit erlauben
        assertThatThrownBy(() -> CompiledCondition.compile(TITLE, REGEX, "(a)\\1"))
                .hasMessageStartingWith("Ungültiger regulärer Ausdruck");
    }

    @Test
    void pathologicalPatternRunsInLinearTime() {
        String text = "a".repeat(50_000) + "!";
        RuleSubject subject = new RuleSubject(1L, null, text, null, null, null, null, null, NOW);
        CompiledCondition evil = CompiledCondition.compile(TITLE, REGEX, "^(a+)+$");
        long start = System.nanoTime();
        assertThat(evil.test(subject, NOW)).isFalse();
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(1));
    }

    @Test
    void matchModesAndEmptyConditions() {
        List<CompiledCondition> conditions = List.of(
                CompiledCondition.compile(TITLE, CONTAINS, "kernel"),
                CompiledCondition.compile(TITLE, CONTAINS, "windows"));
        assertThat(rule(1L, MatchMode.ALL, false, conditions, RuleScope.ALL, null).matches(subject(), NOW)).isFalse();
        assertThat(rule(1L, MatchMode.ANY, false, conditions, RuleScope.ALL, null).matches(subject(), NOW)).isTrue();
        assertThat(rule(1L, MatchMode.ALL, false, List.of(), RuleScope.ALL, null).matches(subject(), NOW)).isTrue();
    }

    @Test
    void scopes() {
        assertThat(rule(1L, MatchMode.ALL, false, List.of(), RuleScope.FEED, 7L).matches(subject(), NOW)).isTrue();
        assertThat(rule(1L, MatchMode.ALL, false, List.of(), RuleScope.FEED, 8L).matches(subject(), NOW)).isFalse();
        assertThat(rule(1L, MatchMode.ALL, false, List.of(), RuleScope.FOLDER, 3L).matches(subject(), NOW)).isTrue();
        assertThat(rule(1L, MatchMode.ALL, false, List.of(), RuleScope.FOLDER, 4L).matches(subject(), NOW)).isFalse();
    }

    @Test
    void collectsActionsInOrderAndStopsProcessing() {
        CompiledRule star = new CompiledRule(1L, "Stern", RuleScope.ALL, null, MatchMode.ALL, false, List.of(),
                List.of(new CompiledRule.ActionSpec(ActionType.STAR, null, null),
                        new CompiledRule.ActionSpec(ActionType.SAVE, 5L, null),
                        new CompiledRule.ActionSpec(ActionType.NOTIFY, null, 4),
                        new CompiledRule.ActionSpec(ActionType.NOTIFY, null, 5)));
        CompiledRule hide = new CompiledRule(2L, "Ausblenden", RuleScope.ALL, null, MatchMode.ALL, true, List.of(),
                List.of(new CompiledRule.ActionSpec(ActionType.HIDE, null, null),
                        new CompiledRule.ActionSpec(ActionType.SAVE, 6L, null)));
        CompiledRule read = new CompiledRule(3L, "Gelesen", RuleScope.ALL, null, MatchMode.ALL, false, List.of(),
                List.of(new CompiledRule.ActionSpec(ActionType.MARK_READ, null, null)));

        RuleOutcome outcome = RuleEngine.evaluate(List.of(star, hide, read), subject(), NOW);
        assertThat(outcome.matchedRuleIds()).containsExactly(1L, 2L);
        assertThat(outcome.star()).isTrue();
        assertThat(outcome.hide()).isTrue();
        assertThat(outcome.hideRuleId()).isEqualTo(2L);
        assertThat(outcome.markRead()).isFalse();
        assertThat(outcome.saveFolderIds()).containsExactly(5L, 6L);
        assertThat(outcome.notifications()).containsExactly(new RuleOutcome.Notify(1L, 4));

        RuleOutcome none = RuleEngine.evaluate(List.of(), subject(), NOW);
        assertThat(none.isEmpty()).isTrue();
    }

    private static CompiledRule rule(Long id, MatchMode mode, boolean stop, List<CompiledCondition> conditions,
                                     RuleScope scope, Long scopeId) {
        return new CompiledRule(id, "R" + id, scope, scopeId, mode, stop, conditions,
                List.of(new CompiledRule.ActionSpec(ActionType.STAR, null, null)));
    }
}
