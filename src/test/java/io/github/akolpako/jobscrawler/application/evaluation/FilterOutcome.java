package io.github.akolpako.jobscrawler.application.evaluation;

import java.util.List;

/**
 * What the filter made of one vacancy.
 *
 * @param claimed  the rules the filter's own answer rejects the vacancy by; empty when it passes it
 * @param breaches the rules a rejected vacancy breaks, as stored
 * @param refused  the rules the server did not count, since the quote is not in the vacancy or names an allowed place
 * @param checks   what the check of rejections said of the vacancy; empty when it gave no usable answer or was not made
 */
record FilterOutcome(
        FilterCase vacancy,
        FilterRules rules,
        Verdict verdict,
        List<Breach> claimed,
        List<Breach> breaches,
        List<Breach> refused,
        List<Check> checks) {

    FilterOutcome {
        claimed = List.copyOf(claimed);
        refused = List.copyOf(refused);
        breaches = List.copyOf(breaches);
        checks = List.copyOf(checks);
    }

    /** Whether the filter rejected the vacancy and it passed all the same. */
    boolean rejectionLost() {
        return verdict == Verdict.PASSED && !claimed.isEmpty();
    }

    /** Whether the check took a rule from a rejection that was lost. */
    boolean droppedByCheck() {
        return rejectionLost() && claimed.size() > refused.size();
    }

    /** Whether the server did not count a rule of a rejection that was lost. */
    boolean refusedByServer() {
        return rejectionLost() && !refused.isEmpty();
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
