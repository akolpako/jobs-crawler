package io.github.akolpako.jobscrawler.adapter.in.rest.vacancy;

import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.evaluation.Rating;
import java.util.List;
import java.util.Optional;
import java.util.function.BiFunction;
import org.jspecify.annotations.Nullable;

/**
 * @param weight what the rule adds to the raw score, in the criteria version the vacancy was rated by
 * @param label  the short name of the rule; {@code null} when the start of the text serves
 * @param found  what the vacancy text shows for the rule, in the rater's words; {@code null} when none was given
 */
public record JudgedRuleBody(
        int n,
        String text,
        int weight,
        @Nullable String label,
        @Nullable String found) {

    /**
     * The rules of one side of a rating with what the text shows for each.
     *
     * @param rating {@code null} for a row without a rating, whose rules then have no finding
     * @param found  the finding of a number on this side, such as {@link Rating#foundOfPlus}
     */
    public static List<JudgedRuleBody> listOf(
            List<Criteria.Rule> rules, @Nullable Rating rating, BiFunction<Rating, Integer, Optional<String>> found) {
        return rules.stream()
                .map(rule -> new JudgedRuleBody(
                        rule.n(),
                        rule.text(),
                        rule.weight(),
                        rule.label(),
                        rating == null ? null : found.apply(rating, rule.n()).orElse(null)))
                .toList();
    }
}
