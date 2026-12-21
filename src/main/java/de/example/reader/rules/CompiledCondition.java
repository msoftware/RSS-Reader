package de.example.reader.rules;

import com.google.re2j.Pattern;
import com.google.re2j.PatternSyntaxException;
import de.example.reader.domain.ConditionField;
import de.example.reader.domain.ConditionOperator;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;

/**
 * Eine geprüfte, ausführbare Bedingung. Vergleiche ignorieren Groß- und Kleinschreibung (FA-E.2.2),
 * reguläre Ausdrücke laufen mit RE2/J in linearer Zeit (FA-E.2.5).
 */
public final class CompiledCondition {

    public static final int MAX_VALUE_LENGTH = 500;
    public static final int MAX_DAYS = 3650;
    public static final int MAX_MINUTES = 600;

    private final ConditionField field;
    private final ConditionOperator operator;
    private final String needle;
    private final Pattern pattern;
    private final Duration age;
    private final int minutes;

    private CompiledCondition(ConditionField field, ConditionOperator operator, String needle, Pattern pattern,
                              Duration age) {
        this(field, operator, needle, pattern, age, 0);
    }

    private CompiledCondition(ConditionField field, ConditionOperator operator, String needle, Pattern pattern,
                              Duration age, int minutes) {
        this.field = field;
        this.operator = operator;
        this.needle = needle;
        this.pattern = pattern;
        this.age = age;
        this.minutes = minutes;
    }

    /**
     * Prüft und übersetzt eine Bedingung.
     *
     * @throws IllegalArgumentException mit einer Meldung für den Nutzer, wenn die Bedingung ungültig ist
     */
    public static CompiledCondition compile(ConditionField field, ConditionOperator operator, String value) {
        if (field == null || operator == null) {
            throw new IllegalArgumentException("Jede Bedingung braucht ein Feld und einen Operator.");
        }
        if (!field.operators().contains(operator)) {
            throw new IllegalArgumentException("Der Operator " + operator + " passt nicht zum Feld " + field + ".");
        }
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Jede Bedingung braucht einen Wert.");
        }
        if (value.length() > MAX_VALUE_LENGTH) {
            throw new IllegalArgumentException("Ein Wert darf höchstens " + MAX_VALUE_LENGTH + " Zeichen lang sein.");
        }
        return switch (operator) {
            case REGEX -> {
                try {
                    yield new CompiledCondition(field, operator, null,
                            Pattern.compile(value, Pattern.CASE_INSENSITIVE), null);
                } catch (PatternSyntaxException e) {
                    throw new IllegalArgumentException("Ungültiger regulärer Ausdruck: " + e.getDescription());
                }
            }
            case OLDER_THAN_DAYS -> {
                int days = parseInt(value);
                if (days < 1 || days > MAX_DAYS) {
                    throw new IllegalArgumentException("Bitte eine Anzahl Tage von 1 bis " + MAX_DAYS + " angeben.");
                }
                yield new CompiledCondition(field, operator, null, null, Duration.ofDays(days));
            }
            case MATCHES -> {
                if (value.strip().length() < 3) {
                    throw new IllegalArgumentException("Eine KI-Bedingung braucht eine Beschreibung, z. B. „Gesponserte Beiträge“.");
                }
                yield new CompiledCondition(field, operator, value.strip(), null, null);
            }
            case LONGER_THAN_MINUTES -> {
                int min = parseInt(value);
                if (min < 1 || min > MAX_MINUTES) {
                    throw new IllegalArgumentException("Bitte eine Anzahl Minuten von 1 bis " + MAX_MINUTES + " angeben.");
                }
                yield new CompiledCondition(field, operator, null, null, null, min);
            }
            default -> new CompiledCondition(field, operator, normalize(value), null, null);
        };
    }

    public boolean test(RuleSubject subject, Instant now) {
        if (field == ConditionField.AI) {
            // Die Antwort des Modells steht vorher im Subject; ohne Antwort trifft die Bedingung nicht zu
            return Boolean.TRUE.equals(subject.aiVerdict(needle));
        }
        if (field == ConditionField.PUBLISHED) {
            return subject.publishedAt() != null && subject.publishedAt().isBefore(now.minus(age));
        }
        if (field == ConditionField.READING_TIME) {
            return subject.readingTimeMinutes() != null && subject.readingTimeMinutes() > minutes;
        }
        if (field == ConditionField.CATEGORY) {
            for (String category : subject.categories()) {
                if (matchesText(category)) {
                    return true;
                }
            }
            return false;
        }
        return matchesText(subject.text(field));
    }

    private boolean matchesText(String text) {
        if (text == null) {
            return operator == ConditionOperator.NOT_CONTAINS;
        }
        return switch (operator) {
            case CONTAINS -> normalize(text).contains(needle);
            case NOT_CONTAINS -> !normalize(text).contains(needle);
            case STARTS_WITH -> normalize(text).startsWith(needle);
            case EQUALS -> normalize(text).equals(needle);
            case REGEX -> pattern.matcher(text).find();
            case OLDER_THAN_DAYS, LONGER_THAN_MINUTES, MATCHES -> false;
        };
    }

    /** KI-Bedingung (FA-E.2.8): wird erst nach allen anderen Bedingungen geprüft. */
    public boolean isAi() {
        return field == ConditionField.AI;
    }

    /** Beschreibung einer KI-Bedingung, sonst {@code null}. */
    public String aiText() {
        return isAi() ? needle : null;
    }

    private static int parseInt(String value) {
        try {
            return Integer.parseInt(value.strip());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static String normalize(String text) {
        return text.strip().toLowerCase(Locale.ROOT);
    }
}
