package io.github.akolpako.jobscrawler.adapter.in.rest.proposal;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.domain.proposal.Decision;
import io.github.akolpako.jobscrawler.domain.proposal.ProposalState;
import io.github.akolpako.jobscrawler.domain.proposal.RuleProposal;
import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * @param previous       the id of the rejected proposal of the same change this one repeats; {@code null} when none
 * @param decidedAt      {@code null} while pending
 * @param decidedVia     {@code chat} or {@code ui}; {@code null} while pending
 * @param reason         the user's words; {@code null} when the user gave none
 * @param appliedTo      the version of the criteria or settings the change went into; only when accepted and written
 * @param alreadyInPlace {@code true} when accepted with the rules holding the change already and nothing written
 */
record RuleProposalResponse(
        String id,
        Instant createdAt,
        String source,
        String evidence,
        int evidenceCount,
        ChangeBody change,
        @Nullable String previous,
        String status,
        @Nullable Instant decidedAt,
        @Nullable String decidedVia,
        @Nullable String reason,
        @Nullable Long appliedTo,
        boolean alreadyInPlace) {

    static RuleProposalResponse from(RuleProposal proposal) {
        ProposalState state = proposal.state();
        Decision decision = state.decision().orElse(null);
        return new RuleProposalResponse(
                Objects.requireNonNull(proposal.id(), "a stored proposal has an id"),
                proposal.createdAt(),
                ApiKeys.of(proposal.source()),
                proposal.evidence(),
                proposal.evidenceCount(),
                ChangeBody.from(proposal.change()),
                proposal.previous(),
                ApiKeys.of(state.status()),
                decision == null ? null : decision.at(),
                decision == null ? null : ApiKeys.of(decision.via()),
                decision == null ? null : decision.reason(),
                state instanceof ProposalState.Accepted accepted ? accepted.appliedTo() : null,
                state instanceof ProposalState.AlreadyInPlace);
    }
}
