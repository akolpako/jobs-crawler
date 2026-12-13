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
 * @param rules every hard rule a rejection fails, each with the phrase that shows it and optionally what it shows
 *              ({@link RuleBreach#found}, refused when blank or too long), in the agent's order; empty exactly with
 *              {@link Verdict#PASS}
 * @param marks hard rules the text leaves unclear about, and {@value Criteria#OTHER} with the agent's text
 */
public record FilterVerdict(Verdict verdict, List<RuleBreach> rules, List<Mark> marks) {

    public FilterVerdict {
        Objects.requireNonNull(verdict, "verdict");
        rules = rules.stream().map(FilterVerdict::checked).toList();
        marks = List.copyOf(marks);
        if (verdict == Verdict.REJECT && rules.isEmpty()) {
            throw new InvalidValueException(EvaluationRefusal.REJECT_WITHOUT_RULES.with());
        }
        if (verdict == Verdict.PASS && !rules.isEmpty()) {
            throw new InvalidValueException(EvaluationRefusal.PASS_WITH_RULES.with());
        }
        requireQuotedOnce(rules);
    }

    private static RuleBreach checked(RuleBreach rule) {
        return new RuleBreach(rule.criterion(), rule.quote(), RuleBreach.checkedFound(rule.criterion(), rule.found()));
    }

    private static void requireQuotedOnce(List<RuleBreach> rules) {
        Set<String> named = new HashSet<>();
        for (RuleBreach rule : rules) {
            String quote = rule.quote();
            if (quote == null || quote.isBlank()) {
                throw new InvalidValueException(EvaluationRefusal.RULE_WITHOUT_QUOTE.with(rule.criterion()));
            }
            if (!named.add(rule.criterion())) {
                throw new InvalidValueException(EvaluationRefusal.RULE_NAMED_TWICE.with(rule.criterion()));
            }
        }
    }
}
