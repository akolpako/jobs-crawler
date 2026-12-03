package io.github.akolpako.jobscrawler.domain.duplicate;

import java.util.Comparator;
import java.util.Objects;

/** The verdict on a pair, the rule that gave it and the signals it read. */
public record PairDecision(PairVerdict verdict, PairRule rule, PairSignals signals) {

    /**
     * The strongest first: a merge, then another strong pair (parallel, reposted, a hidden repost), then a similar
     * one, then none; on a tie a matching reference number, then the larger containment.
     */
    public static final Comparator<PairDecision> STRONGEST_FIRST = Comparator.comparing(PairDecision::strength)
            .thenComparing(decision -> decision.signals().reference() != ReferenceMatch.SAME)
            .thenComparing(decision -> decision.signals().text().containment(), Comparator.reverseOrder());

    public PairDecision {
        Objects.requireNonNull(verdict, "verdict");
        Objects.requireNonNull(rule, "rule");
        Objects.requireNonNull(signals, "signals");
    }

    private Strength strength() {
        if (verdict == PairVerdict.MERGED) {
            return Strength.MERGE;
        }
        if (rule == PairRule.STRONG_REFERENCE || rule == PairRule.STRONG_TEXT) {
            return Strength.STRONG;
        }
        return verdict == PairVerdict.NONE ? Strength.NONE : Strength.SIMILAR;
    }

    private enum Strength {
        MERGE,
        STRONG,
        SIMILAR,
        NONE
    }
}
