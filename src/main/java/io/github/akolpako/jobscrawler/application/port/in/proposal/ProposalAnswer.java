package io.github.akolpako.jobscrawler.application.port.in.proposal;

import io.github.akolpako.jobscrawler.domain.proposal.DecisionChannel;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * The user's answer to a proposal.
 *
 * @param accepted whether the user said yes to it
 * @param reason   the user's words as said; required for a rejection, {@code null} when the user gave none
 */
public record ProposalAnswer(
        boolean accepted, DecisionChannel via, @Nullable String reason) {

    public ProposalAnswer {
        Objects.requireNonNull(via, "via");
    }
}
