package io.github.akolpako.jobscrawler.adapter.in.rest.proposal;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.InvalidRequestException;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.Requests;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestRefusal;
import io.github.akolpako.jobscrawler.application.port.in.proposal.ProposalAnswer;
import io.github.akolpako.jobscrawler.domain.proposal.DecisionChannel;
import org.jspecify.annotations.Nullable;

/**
 * @param decision {@code accepted} or {@code rejected}
 * @param reason   the user's words; required for {@code rejected}
 */
record DecisionRequest(
        @KeysOf(values = {"accepted", "rejected"}) @Nullable String decision,
        @Nullable String reason) {

    private static final String ACCEPTED = "accepted";
    private static final String REJECTED = "rejected";

    ProposalAnswer toAnswer(DecisionChannel via) {
        String key = Requests.required(decision, "decision");
        return switch (key) {
            case ACCEPTED -> new ProposalAnswer(true, via, reason);
            case REJECTED -> new ProposalAnswer(false, via, reason);
            default -> throw new InvalidRequestException(RestRefusal.UNKNOWN_DECISION.with(key, ACCEPTED, REJECTED));
        };
    }
}
