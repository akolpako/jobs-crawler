package io.github.akolpako.jobscrawler.domain.evaluation;

import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Rule;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * The score of a rating in words, {@code +2 Role scope, +3 Stack, -1 Commute = 4, 67/100}: each plus and minus with
 * its weight and the name of its rule in the criteria version the rating was made with.
 */
public final class Breakdown {

    private Breakdown() {}

    /**
     * The breakdown of a rating; empty without a score.
     *
     * @param ratedBy the criteria the rating was made with; {@code null} when that version is gone, and every number
     *                then reads as a placeholder that weighs 0
     */
    public static Optional<String> of(Rating rating, @Nullable Criteria ratedBy) {
        Score score = rating.score();
        if (score == null) {
            return Optional.empty();
        }
        return Optional.of(text(
                score,
                rules(rating.plus(), ratedBy == null ? List.of() : ratedBy.plus(), "Plus "),
                rules(rating.minus(), ratedBy == null ? List.of() : ratedBy.minus(), "Minus ")));
    }

    /** The breakdown of a score made of these rules. */
    public static String text(Score score, List<Rule> plus, List<Rule> minus) {
        List<String> parts = Stream.concat(plus.stream(), minus.stream())
                .map(rule -> (rule.weight() > 0 ? "+" : "") + rule.weight() + " " + rule.name())
                .toList();
        return (parts.isEmpty() ? "nothing" : String.join(", ", parts)) + " = " + score.raw() + ", " + score.value()
                + "/" + Score.MAX;
    }

    /**
     * The rules of these numbers. A number the criteria no longer explain keeps a placeholder text, {@code placeholder}
     * and the number, and weighs 0 rather than disappearing.
     */
    public static List<Rule> rules(List<Integer> numbers, List<Rule> known, String placeholder) {
        return numbers.stream()
                .map(n -> known.stream()
                        .filter(rule -> rule.n() == n)
                        .findFirst()
                        .orElseGet(() -> new Rule(n, placeholder + n, 0)))
                .toList();
    }
}
