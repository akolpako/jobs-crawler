package io.github.akolpako.jobscrawler.application.evaluation;

import java.util.List;

/**
 * What the filter made of one vacancy.
 *
 * @param breaches the rules a rejected vacancy breaks, as stored
 * @param checks   what the check of rejections said of the vacancy; empty when none was made
 */
record FilterOutcome(
        FilterCase vacancy, FilterRules rules, Verdict verdict, List<Breach> breaches, List<Check> checks) {

    FilterOutcome {
        breaches = List.copyOf(breaches);
        checks = List.copyOf(checks);
    }

    /** Whether the filter rejected the vacancy and the check let it pass. */
    boolean dropped() {
        return verdict == Verdict.PASSED && !checks.isEmpty();
    }

    /** What is stored about the vacancy after the run. */
    enum Verdict {
        PASSED,
        REJECTED,
        /** The call failed or the run gave up on the vacancy: it tells nothing about the filter's judgement. */
        MISSING
    }

    record Breach(String rule, String quote, String found) {}

    /** One answer of the check, in the words of the model; an empty text for what it did not give. */
    record Check(String rule, String quote, String states, String failCase, String breaks) {}
}
