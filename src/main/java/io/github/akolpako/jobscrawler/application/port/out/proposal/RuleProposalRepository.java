package io.github.akolpako.jobscrawler.application.port.out.proposal;

import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.proposal.ProposalStatus;
import io.github.akolpako.jobscrawler.domain.proposal.RuleChange;
import io.github.akolpako.jobscrawler.domain.proposal.RuleProposal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Stores the proposals to change the rules and the answers to them. At most one proposal of a change waits. */
public interface RuleProposalRepository {

    /**
     * Stores a new proposal.
     *
     * @return the proposal as stored, with its id and version
     * @throws DuplicateProposalException when a proposal of the same change waits already
     */
    RuleProposal insert(RuleProposal proposal);

    /**
     * Replaces a stored proposal read with {@code proposal.version()}.
     *
     * @return the proposal as stored, with its new version
     * @throws ConcurrentUpdateException when the stored one has another version or is gone
     */
    RuleProposal update(RuleProposal proposal);

    Optional<RuleProposal> findById(String id);

    /** The proposals of the change with this {@link RuleChange#fingerprint()}, newest first. */
    List<RuleProposal> findByChange(String fingerprint);

    /**
     * Newest first.
     *
     * @param statuses the statuses to list; empty for all
     * @param limit    at most this many
     */
    List<RuleProposal> findAll(Collection<ProposalStatus> statuses, int limit);

    /** How many proposals wait for the user's answer. */
    int countPending();
}
