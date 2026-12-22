package io.github.akolpako.jobscrawler.application.port.out.evaluation;

import java.util.Objects;

/**
 * What the check says of one {@link RejectionClaim}.
 *
 * @param claim    the id of the claim
 * @param states   what the vacancy says on the subject of the rule, in the model's words
 * @param failCase the case of the rule's {@code fail} the vacancy shows, copied from it; blank when there is none
 */
public record ClaimAnswer(String claim, String states, String failCase, Breaks breaks) {

    /** Whether the vacancy breaks the rule. */
    public enum Breaks {
        YES,
        NO,
        UNSURE
    }

    public ClaimAnswer {
        Objects.requireNonNull(claim, "claim");
        Objects.requireNonNull(states, "states");
        Objects.requireNonNull(failCase, "failCase");
        Objects.requireNonNull(breaks, "breaks");
    }
}
