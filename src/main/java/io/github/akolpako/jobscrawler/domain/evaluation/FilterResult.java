package io.github.akolpako.jobscrawler.domain.evaluation;

import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.HardRule;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * The outcome of the hard filters as stored: of the filter stage, or a rejection the rating found.
 *
 * @param rules       the hard rules that rejected the vacancy, in the order the agent named them; not empty exactly
 *                    with {@link Verdict#REJECT}
 * @param unconfirmed the hard rules the agent named whose quote is not in the vacancy, so they did not count
 * @param step        the evaluation step that judged the hard filters
 */
public record FilterResult(Verdict verdict, List<RuleBreach> rules, List<RuleBreach> unconfirmed, Step step) {

    /** Every hard filter passed. */
    public static final FilterResult PASSED = new FilterResult(Verdict.PASS, List.of(), List.of(), Step.FILTER);

    /** Filtered out before the text was read: the user blocked the company. */
    public static final FilterResult COMPANY_BLOCKED = new FilterResult(
            Verdict.REJECT, List.of(new RuleBreach(HardRule.COMPANY_BLOCKED, null)), List.of(), Step.FILTER);

    public FilterResult {
        Objects.requireNonNull(verdict, "verdict");
        Objects.requireNonNull(step, "step");
        rules = List.copyOf(rules);
        unconfirmed = List.copyOf(unconfirmed);
        if ((verdict == Verdict.REJECT) == rules.isEmpty()) {
            throw new IllegalArgumentException("A rejection names its rules, a pass none: " + verdict + " " + rules);
        }
        Set<String> keys = new HashSet<>();
        if (!rules.stream().allMatch(rule -> keys.add(rule.criterion()))) {
            throw new IllegalArgumentException("A rule is named twice: " + rules);
        }
    }

    /** A rejection of the filter step by the rules whose quotes were found, the rest kept as unconfirmed. */
    public static FilterResult judged(List<RuleBreach> rules, List<RuleBreach> unconfirmed) {
        return new FilterResult(rules.isEmpty() ? Verdict.PASS : Verdict.REJECT, rules, unconfirmed, Step.FILTER);
    }

    /** A rejection by what the card of a vacancy shows, before its text is downloaded. */
    public static FilterResult rejectedByCard(List<RuleBreach> rules, List<RuleBreach> unconfirmed) {
        return new FilterResult(Verdict.REJECT, rules, unconfirmed, Step.CARD);
    }

    /** Whether the vacancy was filtered out because its company is blocked. */
    public boolean companyBlocked() {
        return rules.size() == 1
                && HardRule.COMPANY_BLOCKED.equals(rules.getFirst().criterion());
    }

    /** The keys of the rules that rejected the vacancy. */
    public List<String> ruleKeys() {
        return rules.stream().map(RuleBreach::criterion).toList();
    }

    public enum Verdict {
        PASS,
        REJECT
    }

    /**
     * Which evaluation step judged the hard filters: the check of the card before the text is downloaded, the filter
     * step (2a), or the rating (2b), which reads the whole text and may still find a hard filter failing.
     */
    public enum Step {
        CARD,
        FILTER,
        RATING
    }
}
