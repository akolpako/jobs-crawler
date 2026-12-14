package io.github.akolpako.jobscrawler.domain.evaluation;

import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Rule;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * The score of a rating in words, {@code +2 Role scope; +3 Stack; -1 Commute = 4, 67/100}: each plus and minus with
 * its weight and the name of its rule in the criteria version the rating was made with. A name may hold commas, so the
 * parts are set off by semicolons, as the UI sets them off.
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
        return Optional.of(text(score, plus(rating, ratedBy), minus(rating, ratedBy)));
    }

    /**
     * The breakdown of a rating with each part named as the UI names its chip: by what the text shows for it when the
     * rater said so, else by the rule's name; empty without a score.
     *
     * @param ratedBy as in {@link #of}
     */
    public static Optional<String> ofFound(Rating rating, @Nullable Criteria ratedBy) {
        Score score = rating.score();
        if (score == null) {
            return Optional.empty();
        }
        return Optional.of(text(
                score,
                named(plus(rating, ratedBy), rating.plusFound()),
                named(minus(rating, ratedBy), rating.minusFound())));
    }

    /** The breakdown of a score made of these rules. */
    public static String text(Score score, List<Rule> plus, List<Rule> minus) {
        List<String> parts = Stream.concat(plus.stream(), minus.stream())
                .map(rule -> (rule.weight() > 0 ? "+" : "") + rule.weight() + " " + rule.name())
                .toList();
        return (parts.isEmpty() ? "nothing" : String.join("; ", parts)) + " = " + score.raw() + ", " + score.value()
                + "/" + Score.MAX;
    }

    /**
     * The pluses of a rating as rules. A number the criteria no longer explain reads as a placeholder and weighs 0
     * rather than disappearing.
     *
     * @param ratedBy as in {@link #of}
     */
    public static List<Rule> plus(Rating rating, @Nullable Criteria ratedBy) {
        return rules(rating.plus(), ratedBy == null ? List.of() : ratedBy.plus(), "Plus ");
    }

    /** The minuses of a rating as rules, the server's ones included, as {@link #plus}. */
    public static List<Rule> minus(Rating rating, @Nullable Criteria ratedBy) {
        return rules(rating.minus(), ratedBy == null ? List.of() : ratedBy.minus(), "Minus ");
    }

    private static List<Rule> rules(List<Integer> numbers, List<Rule> known, String placeholder) {
        return numbers.stream()
                .map(n -> known.stream()
                        .filter(rule -> rule.n() == n)
                        .findFirst()
                        .orElseGet(() -> new Rule(n, placeholder + n, 0)))
                .toList();
    }

    /** Each rule with a finding takes its words as its label, which is the name the text uses. */
    private static List<Rule> named(List<Rule> rules, List<Finding> findings) {
        return rules.stream()
                .map(rule -> findings.stream()
                        .filter(finding -> finding.n() == rule.n())
                        .findFirst()
                        .map(finding -> new Rule(rule.n(), rule.text(), rule.weight(), finding.words()))
                        .orElse(rule))
                .toList();
    }
}
