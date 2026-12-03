package io.github.akolpako.jobscrawler.domain.evaluation;

import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Mark;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult.Verdict;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * What the filter agent says about one vacancy, before the server checks the quotes.
 *
 * @param rules every hard rule a rejection fails, each with the phrase that shows it, in the agent's order; empty
 *              exactly with {@link Verdict#PASS}
 * @param marks hard rules the text leaves unclear about, and {@value Criteria#OTHER} with the agent's text
 */
public record FilterVerdict(Verdict verdict, List<RuleBreach> rules, List<Mark> marks) {

    public FilterVerdict {
        Objects.requireNonNull(verdict, "verdict");
        rules = List.copyOf(rules);
        marks = List.copyOf(marks);
        if (verdict == Verdict.REJECT && rules.isEmpty()) {
            throw new InvalidValueException("A rejection names every hard rule that fails in rules");
        }
        if (verdict == Verdict.PASS && !rules.isEmpty()) {
            throw new InvalidValueException("A pass names no rule; unclear rules go to marks");
        }
        requireQuotedOnce(rules);
    }

    private static void requireQuotedOnce(List<RuleBreach> rules) {
        Set<String> named = new HashSet<>();
        for (RuleBreach rule : rules) {
            String quote = rule.quote();
            if (quote == null || quote.isBlank()) {
                throw new InvalidValueException(
                        "Rule '" + rule.criterion() + "' has no quote: copy the sentence that shows it");
            }
            if (!named.add(rule.criterion())) {
                throw new InvalidValueException("Rule '" + rule.criterion() + "' is named twice");
            }
        }
    }
}
