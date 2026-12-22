package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.application.evaluation.RatingOutcome.Verdict;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.LongStream;
import java.util.stream.Stream;

/**
 * The outcomes of a measurement of the rating step as text. The pass marks are fixed for {@value #REPEATS} repeats of
 * every case; with fewer they are not judged.
 */
final class RatingTally {

    static final int REPEATS = 5;

    private static final int LEAST_REJECTED_PER_CASE = 4;
    private static final int MOST_WRONG_PER_CASE = 1;

    private final List<FilterCase> cases;
    private final List<RatingOutcome> outcomes;

    RatingTally(List<FilterCase> cases, List<RatingOutcome> outcomes) {
        this.cases = List.copyOf(cases);
        this.outcomes = List.copyOf(outcomes);
    }

    List<String> lines() {
        return Stream.of(
                        List.of("", "Must be rejected"),
                        perCase(RatingCases::breach),
                        List.of("", "Must be rated"),
                        perCase(vacancy -> !RatingCases.breach(vacancy)),
                        marks())
                .flatMap(List::stream)
                .toList();
    }

    private List<String> perCase(Predicate<FilterCase> wanted) {
        return cases.stream()
                .filter(wanted)
                .flatMap(vacancy -> Stream.concat(
                        Stream.of(summary(vacancy)), of(vacancy).stream().flatMap(found -> words(found).stream())))
                .toList();
    }

    private String summary(FilterCase vacancy) {
        List<RatingOutcome> of = of(vacancy);
        return "  %s: rejected %d of %d, by the rule %s %d, rated %d, no verdict %d"
                .formatted(
                        vacancy.name(),
                        count(of, found -> found.verdict() == Verdict.REJECTED),
                        of.size(),
                        vacancy.rule(),
                        count(of, RatingOutcome::rejectedByItsRule),
                        count(of, found -> found.verdict() == Verdict.RATED),
                        count(of, found -> found.verdict() == Verdict.MISSING));
    }

    private static List<String> words(RatingOutcome found) {
        List<String> lines = new ArrayList<>();
        lines.add("    [%s] %s; first answer: %s; corrections: %d; %s"
                .formatted(
                        found.verdict(),
                        found.stored().isEmpty() ? "nothing stored" : found.stored(),
                        found.first().title(),
                        found.corrections(),
                        found.variant().title()));
        found.problems().forEach(problem -> lines.add("      refused: " + problem));
        return lines;
    }

    private List<String> marks() {
        List<String> lines = new ArrayList<>(List.of("", "Pass marks"));
        if (cases.stream().anyMatch(vacancy -> of(vacancy).size() != REPEATS)) {
            lines.add("  not judged: they are fixed for " + REPEATS + " repeats of every case");
            return lines;
        }
        List<RatingOutcome> breaches = of(RatingCases::breach);
        List<RatingOutcome> ordinary = of(vacancy -> !RatingCases.breach(vacancy));
        long rejected = count(breaches, RatingOutcome::rejectedByItsRule);
        long fewest = perCase(RatingCases::breach, RatingOutcome::rejectedByItsRule)
                .min()
                .orElse(REPEATS);
        long wrong = count(ordinary, found -> found.verdict() == Verdict.REJECTED);
        long worst = perCase(vacancy -> !RatingCases.breach(vacancy), found -> found.verdict() == Verdict.REJECTED)
                .max()
                .orElse(0);
        long missing = count(outcomes, found -> found.verdict() == Verdict.MISSING);
        lines.add(mark(
                "must be rejected, by the right rule: %d of %d, at least 9 of 10".formatted(rejected, breaches.size()),
                rejected * 10 >= breaches.size() * 9L));
        lines.add(mark(
                "must be rejected, the worst case: %d of %d, at least %d"
                        .formatted(fewest, REPEATS, LEAST_REJECTED_PER_CASE),
                fewest >= LEAST_REJECTED_PER_CASE));
        lines.add(mark(
                "must be rated, rejected: %d of %d, at most 1 in 20".formatted(wrong, ordinary.size()),
                wrong * 20 <= ordinary.size()));
        lines.add(mark(
                "must be rated, the worst case: %d of %d rejected, at most %d"
                        .formatted(worst, REPEATS, MOST_WRONG_PER_CASE),
                worst <= MOST_WRONG_PER_CASE));
        lines.add(mark("without a verdict: %d, none allowed".formatted(missing), missing == 0));
        return lines;
    }

    private static String mark(String text, boolean met) {
        return "  " + (met ? "met" : "MISSED") + "  " + text;
    }

    private LongStream perCase(Predicate<FilterCase> wanted, Predicate<RatingOutcome> counted) {
        return cases.stream().filter(wanted).mapToLong(vacancy -> count(of(vacancy), counted));
    }

    private List<RatingOutcome> of(FilterCase vacancy) {
        return of(vacancy::equals);
    }

    private List<RatingOutcome> of(Predicate<FilterCase> wanted) {
        return outcomes.stream().filter(found -> wanted.test(found.vacancy())).toList();
    }

    private static long count(List<RatingOutcome> outcomes, Predicate<RatingOutcome> wanted) {
        return outcomes.stream().filter(wanted).count();
    }
}
