package io.github.akolpako.jobscrawler.adapter.in.rest.vacancy;

import io.github.akolpako.jobscrawler.domain.evaluation.RuleBreach;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @param quote the phrase of the vacancy the rule rests on; {@code null} for a blocked company
 * @param found what the vacancy shows for the rule in a few words, such as {@code German required}; {@code null} when
 *              the rater gave none
 */
record RuleBody(
        String criterion, @Nullable String quote, @Nullable String found) {

    static List<RuleBody> listOf(List<RuleBreach> rules) {
        return rules.stream()
                .map(rule -> new RuleBody(rule.criterion(), rule.quote(), rule.found()))
                .toList();
    }
}
