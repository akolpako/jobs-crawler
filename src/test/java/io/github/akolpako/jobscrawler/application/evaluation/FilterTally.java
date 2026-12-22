package io.github.akolpako.jobscrawler.application.evaluation;

import static java.util.stream.Collectors.counting;
import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.joining;

import io.github.akolpako.jobscrawler.application.evaluation.FilterCase.Group;
import io.github.akolpako.jobscrawler.application.evaluation.FilterOutcome.Verdict;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * The outcomes of a measurement as text. The pass marks are fixed for {@value #REPEATS} repeats of every case; with
 * fewer they are not judged. A vacancy without a verdict counts against every mark: a pass mark cannot be met by
 * calls that failed.
 */
final class FilterTally {

    static final int REPEATS = 20;

    private static final int MOST_WRONG_PER_CASE = 2;
    private static final int LEAST_REJECTED_PER_CASE = 17;

    private final List<FilterCase> cases;
    private final List<FilterOutcome> outcomes;

    FilterTally(List<FilterCase> cases, List<FilterOutcome> outcomes) {
        this.cases = List.copyOf(cases);
        this.outcomes = List.copyOf(outcomes);
    }

    List<String> lines() {
        return Stream.of(perCase(), perRules(), details(), marks())
                .flatMap(List::stream)
                .toList();
    }

    private List<String> perCase() {
        List<String> lines = new ArrayList<>();
        for (Group group : Group.values()) {
            lines.add("");
            lines.add("Group: " + group.title());
            cases.stream().filter(found -> found.group() == group).forEach(found -> lines.add(line(found)));
        }
        return lines;
    }

    private String line(FilterCase vacancy) {
        List<FilterOutcome> of = of(found -> found.vacancy().equals(vacancy));
        long rejected = count(of, Verdict.REJECTED);
        String rules = of.stream()
                .flatMap(found -> found.breaches().stream())
                .collect(groupingBy(FilterOutcome.Breach::rule, TreeMap::new, counting()))
                .entrySet()
                .stream()
                .map(entry -> entry.getKey() + " " + entry.getValue())
                .collect(joining(", "));
        return "  %s: rejected %d of %d%s, dropped by the check %d, refused by the server %d, no verdict %d"
                .formatted(
                        vacancy.name(),
                        rejected,
                        of.size(),
                        rules.isEmpty() ? "" : " (" + rules + ")",
                        of.stream().filter(FilterOutcome::droppedByCheck).count(),
                        of.stream().filter(FilterOutcome::refusedByServer).count(),
                        count(of, Verdict.MISSING));
    }

    private List<String> perRules() {
        List<String> lines = new ArrayList<>(List.of("", "Rejected by variant of the rules"));
        for (FilterRules rules : FilterRules.values()) {
            List<FilterOutcome> of = of(found -> found.rules() == rules);
            if (!of.isEmpty()) {
                lines.add("  " + rules.title() + ": "
                        + Stream.of(Group.values())
                                .map(group -> group.title() + " " + rejectedOf(of, group))
                                .collect(joining("; ")));
            }
        }
        return lines;
    }

    private static String rejectedOf(List<FilterOutcome> outcomes, Group group) {
        List<FilterOutcome> of = outcomes.stream()
                .filter(found -> found.vacancy().group() == group)
                .toList();
        return count(of, Verdict.REJECTED) + " of " + of.size();
    }

    /** The words behind every wrong verdict and behind every rejection of the filter that was lost. */
    private List<String> details() {
        List<String> lines = new ArrayList<>(List.of("", "Wrong verdicts and lost rejections"));
        outcomes.stream().filter(FilterTally::worthReading).forEach(found -> {
            lines.add("  [" + found.verdict() + "] " + found.vacancy().name() + ", "
                    + found.rules().title());
            lines.add("    filter: " + (found.claimed().isEmpty() ? "passed it" : "rejected it"));
            found.claimed().forEach(breach -> lines.add(words("filter", breach)));
            found.breaches().forEach(breach -> lines.add(words("stored", breach)));
            found.refused().forEach(breach -> lines.add(words("refused by the server", breach)));
            if (found.droppedByCheck() && found.checks().isEmpty()) {
                lines.add("    check: no usable answer");
            }
            found.checks()
                    .forEach(
                            check -> lines.add("    check: %s, quote \"%s\", states \"%s\", fail case \"%s\", breaks %s"
                                    .formatted(
                                            check.rule(),
                                            check.quote(),
                                            check.states(),
                                            check.failCase(),
                                            check.breaks())));
        });
        if (lines.size() == 2) {
            lines.add("  none");
        }
        return lines;
    }

    private static String words(String who, FilterOutcome.Breach breach) {
        return "    %s: %s, quote \"%s\", found \"%s\"".formatted(who, breach.rule(), breach.quote(), breach.found());
    }

    private static boolean worthReading(FilterOutcome found) {
        boolean wanted = found.vacancy().group() == Group.MUST_REJECT;
        return found.rejectionLost() || found.verdict() == (wanted ? Verdict.PASSED : Verdict.REJECTED);
    }

    private List<String> marks() {
        List<String> lines = new ArrayList<>(List.of("", "Pass marks"));
        if (cases.stream()
                .anyMatch(
                        vacancy -> of(found -> found.vacancy().equals(vacancy)).size() != REPEATS)) {
            lines.add("  not judged: they are fixed for " + REPEATS + " repeats of every case");
            return lines;
        }
        long wrong = againstPassing(Group.MUST_PASS);
        long worst = mostWrong();
        long rejected = rejected(Group.MUST_REJECT);
        long fewest = fewestRejected();
        long borderline = size(Group.BORDERLINE) - againstPassing(Group.BORDERLINE);
        int passes = size(Group.MUST_PASS);
        int breaches = size(Group.MUST_REJECT);
        lines.add(mark("must pass, wrongly rejected: %d of %d, at most 4".formatted(wrong, passes), wrong <= 4));
        lines.add(mark(
                "must pass, the worst case: %d of %d, at most %d".formatted(worst, REPEATS, MOST_WRONG_PER_CASE),
                worst <= MOST_WRONG_PER_CASE));
        lines.add(mark(
                "must be rejected, rejected: %d of %d, at least 152".formatted(rejected, breaches), rejected >= 152));
        lines.add(mark(
                "must be rejected, the worst case: %d of %d, at least %d"
                        .formatted(fewest, REPEATS, LEAST_REJECTED_PER_CASE),
                fewest >= LEAST_REJECTED_PER_CASE));
        lines.add(mark(
                "borderline, passed: %d of %d, at least 72".formatted(borderline, size(Group.BORDERLINE)),
                borderline >= 72));
        long missing = count(outcomes, Verdict.MISSING);
        if (missing > 0) {
            lines.add("  counted against the marks for want of a verdict: " + missing);
        }
        return lines;
    }

    private static String mark(String text, boolean met) {
        return "  " + (met ? "met" : "MISSED") + "  " + text;
    }

    private int size(Group group) {
        return of(found -> found.vacancy().group() == group).size();
    }

    private long rejected(Group group) {
        return count(of(found -> found.vacancy().group() == group), Verdict.REJECTED);
    }

    private long againstPassing(Group group) {
        return of(found -> found.vacancy().group() == group && found.verdict() != Verdict.PASSED)
                .size();
    }

    private long mostWrong() {
        return perCaseOf(Group.MUST_PASS, of -> of.size() - count(of, Verdict.PASSED))
                .max(Long::compare)
                .orElse(0L);
    }

    private long fewestRejected() {
        return perCaseOf(Group.MUST_REJECT, of -> count(of, Verdict.REJECTED))
                .min(Long::compare)
                .orElse(0L);
    }

    private Stream<Long> perCaseOf(Group group, Function<List<FilterOutcome>, Long> number) {
        return cases.stream()
                .filter(vacancy -> vacancy.group() == group)
                .map(vacancy -> number.apply(of(found -> found.vacancy().equals(vacancy))));
    }

    private List<FilterOutcome> of(Predicate<FilterOutcome> wanted) {
        return outcomes.stream().filter(wanted).toList();
    }

    private static long count(List<FilterOutcome> outcomes, Verdict verdict) {
        return outcomes.stream().filter(found -> found.verdict() == verdict).count();
    }
}
