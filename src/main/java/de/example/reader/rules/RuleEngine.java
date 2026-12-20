package de.example.reader.rules;

import java.time.Instant;
import java.util.List;

/** Wendet Regeln in ihrer Reihenfolge auf einen Artikel an (FA-E.2.4). */
public final class RuleEngine {

    private RuleEngine() {
    }

    public static RuleOutcome evaluate(List<CompiledRule> rules, RuleSubject subject, Instant now) {
        RuleOutcome outcome = new RuleOutcome();
        for (CompiledRule rule : rules) {
            if (rule.matches(subject, now)) {
                outcome.apply(rule);
                if (rule.stopProcessing()) {
                    break;
                }
            }
        }
        return outcome;
    }
}
