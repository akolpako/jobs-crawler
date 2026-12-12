package io.github.akolpako.jobscrawler.adapter.in.mcp.review;

import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.evaluation.Rating;
import java.util.List;
import java.util.Optional;
import java.util.function.BiFunction;
import org.jspecify.annotations.Nullable;

/**
 * @param weight what the rule adds to the raw score
 * @param found  what the vacancy text shows for the rule, in the rater's words; {@code null} when none was given
 */
record ReviewRuleView(
        int n, String text, int weight, @Nullable String found) {

    /**
     * The rules of one side of a rating with what the text shows for each.
     *
     * @param rating {@code null} for a row without a rating, whose rules then have no finding
     * @param found  the finding of a number on this side, such as {@link Rating#foundOfPlus}
     */
    static List<ReviewRuleView> listOf(
            List<Criteria.Rule> rules, @Nullable Rating rating, BiFunction<Rating, Integer, Optional<String>> found) {
        return rules.stream()
                .map(rule -> new ReviewRuleView(
                        rule.n(),
                        rule.text(),
                        rule.weight(),
                        rating == null ? null : found.apply(rating, rule.n()).orElse(null)))
                .toList();
    }
}
