package io.github.akolpako.jobscrawler.domain.proposal;

import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.Texts;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * The agent's proposal to change one rule, built on statistics, and the user's answer to it. Only the user decides:
 * the agent proposes and passes the user's answer on.
 *
 * @param id            {@code null} until it is stored
 * @param evidence      the grounds for people, with the figures
 * @param evidenceCount the figure the grounds rest on: rejections, marks or titles; at least 1
 * @param previous      the id of the last rejected proposal of the same change; {@code null} when there is none
 * @param version       the optimistic lock version; {@code null} until it is stored
 */
public record RuleProposal(
        @Nullable String id,
        Instant createdAt,
        ProposalSource source,
        String evidence,
        int evidenceCount,
        RuleChange change,
        @Nullable String previous,
        ProposalState state,
        @Nullable Long version) {

    public RuleProposal {
        Objects.requireNonNull(createdAt, "createdAt");
        Objects.requireNonNull(source, "source");
        evidence = Texts.requireNonBlank(evidence, "evidence").strip();
        if (evidenceCount < 1) {
            throw new InvalidValueException("evidenceCount must be at least 1");
        }
        Objects.requireNonNull(change, "change");
        Objects.requireNonNull(state, "state");
    }

    /** A new proposal waiting for the user; see {@link #repeating} for one after a rejection. */
    public static RuleProposal propose(
            Instant createdAt, ProposalSource source, String evidence, int evidenceCount, RuleChange change) {
        return new RuleProposal(
                null, createdAt, source, evidence, evidenceCount, change, null, new ProposalState.Pending(), null);
    }

    /** This proposal referring to the last rejected one of the same change, see {@link #previousOf}. */
    public RuleProposal repeating(String rejected) {
        return new RuleProposal(id, createdAt, source, evidence, evidenceCount, change, rejected, state, version);
    }

    /**
     * Whether a new proposal of a change may be made after the proposals of the same change: not while one waits for
     * the user, nor after a rejection until the evidence has at least doubled.
     *
     * @param sameChange    the stored proposals with the same {@link RuleChange#fingerprint()}
     * @param evidenceCount the evidence of the new proposal
     * @return the id of the last rejected one, for {@code previous}; empty when none was rejected
     * @throws IllegalTransitionException when the new proposal repeats one too soon
     */
    public static Optional<String> previousOf(List<RuleProposal> sameChange, int evidenceCount) {
        Optional<RuleProposal> pending = sameChange.stream()
                .filter(proposal -> proposal.status() == ProposalStatus.PENDING)
                .findFirst();
        if (pending.isPresent()) {
            throw new IllegalTransitionException(waiting(pending.get().id()));
        }
        Optional<RuleProposal> rejected = sameChange.stream()
                .filter(proposal -> proposal.status() == ProposalStatus.REJECTED)
                .max(Comparator.comparing(RuleProposal::createdAt));
        if (rejected.isEmpty()) {
            return Optional.empty();
        }
        RuleProposal last = rejected.get();
        if (evidenceCount < 2 * last.evidenceCount()) {
            throw new IllegalTransitionException("The user rejected this change in proposal " + last.id()
                    + " on evidence " + last.evidenceCount() + "; propose it again when the evidence reaches "
                    + 2 * last.evidenceCount() + ", not at " + evidenceCount);
        }
        return Optional.ofNullable(last.id());
    }

    /** The refusal of a second proposal of a change while {@code id} waits for the user. */
    public static String waiting(@Nullable String id) {
        return "Proposal " + id + " of the same change waits for the user's answer";
    }

    public ProposalStatus status() {
        return state.status();
    }

    /** The change was applied and went into version {@code appliedTo} of the criteria or settings. */
    public RuleProposal accept(Decision decision, long appliedTo) {
        return withState(new ProposalState.Accepted(decision, appliedTo));
    }

    /** The user accepted, and the rules held the result already: nothing is written. */
    public RuleProposal acceptInPlace(Decision decision) {
        return withState(new ProposalState.AlreadyInPlace(decision));
    }

    /** @throws InvalidValueException when the decision has no reason */
    public RuleProposal reject(Decision decision) {
        return withState(new ProposalState.Rejected(decision));
    }

    /** The user accepted, but the rule had changed otherwise since: nothing is applied. */
    public RuleProposal outdate(Decision decision) {
        return withState(new ProposalState.Outdated(decision));
    }

    /** @throws IllegalTransitionException when the proposal is decided already */
    public void requirePending() {
        if (status() != ProposalStatus.PENDING) {
            throw new IllegalTransitionException(
                    "Proposal " + id + " is " + status().name().toLowerCase(Locale.ROOT) + " already");
        }
    }

    /** This proposal as a store gives it back. */
    public RuleProposal stored(String id, long version) {
        return new RuleProposal(id, createdAt, source, evidence, evidenceCount, change, previous, state, version);
    }

    private RuleProposal withState(ProposalState next) {
        requirePending();
        return new RuleProposal(id, createdAt, source, evidence, evidenceCount, change, previous, next, version);
    }
}
