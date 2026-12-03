package io.github.akolpako.jobscrawler.adapter.in.mcp.proposal;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpKeys;
import io.github.akolpako.jobscrawler.domain.proposal.Decision;
import io.github.akolpako.jobscrawler.domain.proposal.ProposalState;
import io.github.akolpako.jobscrawler.domain.proposal.RuleProposal;
import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * @param decidedAt  absent while pending
 * @param decidedVia {@code chat} or {@code ui}; absent while pending
 * @param reason     the user's words; absent when the user gave none
 * @param appliedTo      the version of the criteria or settings the change went into; only when accepted and
 *                       written
 * @param alreadyInPlace {@code true} when accepted with the rules holding the change already, nothing written;
 *                       absent otherwise
 */
record RuleProposalView(
        String id,
        Instant createdAt,
        String source,
        String evidence,
        int evidenceCount,
        ChangeView change,
        @Nullable String previous,
        String status,
        @Nullable Instant decidedAt,
        @Nullable String decidedVia,
        @Nullable String reason,
        @Nullable Long appliedTo,
        @Nullable Boolean alreadyInPlace) {

    static RuleProposalView from(RuleProposal proposal) {
        ProposalState state = proposal.state();
        Decision decision = state.decision().orElse(null);
        return new RuleProposalView(
                Objects.requireNonNull(proposal.id(), "a stored proposal has an id"),
                proposal.createdAt(),
                McpKeys.of(proposal.source()),
                proposal.evidence(),
                proposal.evidenceCount(),
                ChangeView.from(proposal.change()),
                proposal.previous(),
                McpKeys.of(state.status()),
                decision == null ? null : decision.at(),
                decision == null ? null : McpKeys.of(decision.via()),
                decision == null ? null : decision.reason(),
                state instanceof ProposalState.Accepted accepted ? accepted.appliedTo() : null,
                state instanceof ProposalState.AlreadyInPlace ? Boolean.TRUE : null);
    }
}
