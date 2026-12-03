package io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy;

import io.github.akolpako.jobscrawler.domain.evaluation.RuleBreach;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** @param quote the phrase of the vacancy the rule rests on; {@code null} for a blocked company */
public record RuleView(String criterion, @Nullable String quote) {

    static List<RuleView> listOf(List<RuleBreach> rules) {
        return rules.stream()
                .map(rule -> new RuleView(rule.criterion(), rule.quote()))
                .toList();
    }
}
