package io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy;

import io.github.akolpako.jobscrawler.domain.evaluation.RuleBreach;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @param quote the phrase of the vacancy the rule rests on; {@code null} for a blocked company
 * @param found what the vacancy shows for the rule in a few words; {@code null} when the rater gave none
 */
public record RuleView(
        String criterion, @Nullable String quote, @Nullable String found) {

    static List<RuleView> listOf(List<RuleBreach> rules) {
        return rules.stream()
                .map(rule -> new RuleView(rule.criterion(), rule.quote(), rule.found()))
                .toList();
    }
}
