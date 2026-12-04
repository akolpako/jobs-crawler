package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.proposal.DuplicateProposalException;
import io.github.akolpako.jobscrawler.application.port.out.proposal.RuleProposalRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.domain.proposal.ProposalStatus;
import io.github.akolpako.jobscrawler.domain.proposal.RuleProposal;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

public final class FakeRuleProposalRepository implements RuleProposalRepository {

    private static final Comparator<RuleProposal> NEWEST_FIRST = Comparator.comparing(RuleProposal::createdAt)
            .thenComparing(RuleProposal::id)
            .reversed();

    private final Map<String, RuleProposal> proposals = new LinkedHashMap<>();
    private int nextId = 1;

    @Override
    public synchronized RuleProposal insert(RuleProposal proposal) {
        if (proposal.id() != null || proposal.version() != null) {
            throw new IllegalArgumentException("Proposal " + proposal.id() + " is already stored");
        }
        requireNoOtherPending(proposal, null);
        RuleProposal stored = proposal.stored(String.format("proposal-%03d", nextId++), 0L);
        proposals.put(stored.id(), stored);
        return stored;
    }

    @Override
    public synchronized RuleProposal update(RuleProposal proposal) {
        String id = proposal.id();
        Long version = proposal.version();
        if (id == null || version == null) {
            throw new IllegalArgumentException("Proposal is not stored yet");
        }
        RuleProposal current = proposals.get(id);
        if (current == null || !version.equals(current.version())) {
            throw new ConcurrentUpdateException(StoreRefusal.PROPOSAL_CHANGED.with(id));
        }
        requireNoOtherPending(proposal, id);
        RuleProposal stored = proposal.stored(id, version + 1);
        proposals.put(id, stored);
        return stored;
    }

    @Override
    public synchronized Optional<RuleProposal> findById(String id) {
        return Optional.ofNullable(proposals.get(id));
    }

    @Override
    public synchronized List<RuleProposal> findByChange(String fingerprint) {
        return proposals.values().stream()
                .filter(proposal -> proposal.change().fingerprint().equals(fingerprint))
                .sorted(NEWEST_FIRST)
                .toList();
    }

    @Override
    public synchronized List<RuleProposal> findAll(Collection<ProposalStatus> statuses, int limit) {
        return proposals.values().stream()
                .filter(proposal -> statuses.isEmpty() || statuses.contains(proposal.status()))
                .sorted(NEWEST_FIRST)
                .limit(limit)
                .toList();
    }

    @Override
    public synchronized int countPending() {
        return (int) proposals.values().stream()
                .filter(proposal -> proposal.status() == ProposalStatus.PENDING)
                .count();
    }

    /** The stored proposal; throws when it is missing. */
    public RuleProposal get(String id) {
        return findById(id).orElseThrow(() -> new IllegalStateException("No proposal " + id));
    }

    private void requireNoOtherPending(RuleProposal proposal, @Nullable String id) {
        String fingerprint = proposal.change().fingerprint();
        boolean taken = proposal.status() == ProposalStatus.PENDING
                && proposals.values().stream()
                        .filter(other -> !Objects.equals(other.id(), id))
                        .anyMatch(other -> other.status() == ProposalStatus.PENDING
                                && other.change().fingerprint().equals(fingerprint));
        if (taken) {
            throw new DuplicateProposalException(fingerprint);
        }
    }
}
