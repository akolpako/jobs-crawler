package io.github.akolpako.jobscrawler.domain.fixture;

import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult.Step;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult.Verdict;
import io.github.akolpako.jobscrawler.domain.evaluation.RuleBreach;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** Outcomes of the hard rules as a vacancy stores them. */
public final class FilterResultFixture {

    private FilterResultFixture() {}

    /** A rule with the phrase that shows it; {@code quote} is {@code null} only for old verdicts. */
    public static RuleBreach rule(String criterion, @Nullable String quote) {
        return new RuleBreach(criterion, quote);
    }

    /** A rule with the phrase that shows it and the rater's words for what the vacancy shows. */
    public static RuleBreach rule(String criterion, String quote, String found) {
        return new RuleBreach(criterion, quote, found);
    }

    /** Filtered out by the filter step for one rule. */
    public static FilterResult rejected(String criterion, String quote) {
        return rejected(rule(criterion, quote));
    }

    /** Filtered out by the filter step for every rule of {@code rules}, in that order. */
    public static FilterResult rejected(RuleBreach... rules) {
        return new FilterResult(Verdict.REJECT, List.of(rules), List.of(), Step.FILTER);
    }

    /** Filtered out by the filter step for {@code rules}; the agent also named {@code unconfirmed}, not found. */
    public static FilterResult rejected(List<RuleBreach> rules, List<RuleBreach> unconfirmed) {
        return new FilterResult(Verdict.REJECT, rules, unconfirmed, Step.FILTER);
    }

    /** Filtered out by the rating for one rule. */
    public static FilterResult rejectedAtRating(String criterion, String quote) {
        return rejectedAtRating(rule(criterion, quote));
    }

    /** Filtered out by the rating for {@code rule}. */
    public static FilterResult rejectedAtRating(RuleBreach rule) {
        return new FilterResult(Verdict.REJECT, List.of(rule), List.of(), Step.RATING);
    }

    /** Passed: the one rule the agent named did not count, as its quote is not in the vacancy. */
    public static FilterResult passedUnconfirmed(String criterion, @Nullable String quote) {
        return passedUnconfirmed(rule(criterion, quote));
    }

    /** Passed: none of the rules the agent named counted, as their quotes are not in the vacancy. */
    public static FilterResult passedUnconfirmed(RuleBreach... rules) {
        return new FilterResult(Verdict.PASS, List.of(), List.of(rules), Step.FILTER);
    }
}
