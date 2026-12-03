package io.github.akolpako.jobscrawler.domain.fixture;

import io.github.akolpako.jobscrawler.domain.proposal.ChangeOp;
import io.github.akolpako.jobscrawler.domain.proposal.Decision;
import io.github.akolpako.jobscrawler.domain.proposal.DecisionChannel;
import io.github.akolpako.jobscrawler.domain.proposal.ProposalSource;
import io.github.akolpako.jobscrawler.domain.proposal.ProposalState;
import io.github.akolpako.jobscrawler.domain.proposal.RuleChange;
import io.github.akolpako.jobscrawler.domain.proposal.RuleProposal;
import io.github.akolpako.jobscrawler.domain.proposal.RuleTarget;
import io.github.akolpako.jobscrawler.domain.proposal.RuleValue;
import java.time.Instant;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * A proposal waiting for the user, not stored: add the hard rule "Security clearance" (fail only), from the
 * user's rejections, on evidence 3. The changes it offers fit {@link CriteriaFixture} and {@link SettingsFixture}.
 */
public final class RuleProposalFixture {

    /** Adds a hard rule {@code Security clearance} that rejects; {@link CriteriaFixture} has no such rule. */
    public static final RuleChange ADD_CLEARANCE = RuleChange.of(
            RuleTarget.HARD_RULE,
            ChangeOp.ADD,
            null,
            null,
            new RuleValue.HardRuleValue(null, "Security clearance", "Swiss security clearance required", null, null));

    /** Makes minus 2 of {@link CriteriaFixture} heavier. */
    public static final RuleChange HEAVIER_CONSULTING = RuleChange.of(
            RuleTarget.MINUS,
            ChangeOp.UPDATE,
            "2",
            new RuleValue.ScoredRuleValue(2, "Consulting or body leasing", -3, null),
            new RuleValue.ScoredRuleValue(2, "Consulting or body leasing", -5, null));

    /** Drops the pass word {@code entwickler} of {@link SettingsFixture}. */
    public static final RuleChange DROP_ENTWICKLER = RuleChange.of(
            RuleTarget.TITLE_PASS, ChangeOp.REMOVE, "entwickler", new RuleValue.TitleWord("entwickler"), null);

    /** Adds the override {@code kotlin}; {@link SettingsFixture} has none of that name. */
    public static final RuleChange OVERRIDE_KOTLIN =
            RuleChange.of(RuleTarget.TITLE_OVERRIDE, ChangeOp.ADD, null, null, new RuleValue.TitleWord("kotlin"));

    private @Nullable String id;
    private Instant createdAt = Instant.parse("2026-11-20T08:00:00Z");
    private ProposalSource source = ProposalSource.REJECT_REASONS;
    private String evidence = "3 of 5 rejections in 30 days were for a required security clearance";
    private int evidenceCount = 3;
    private RuleChange change = ADD_CLEARANCE;
    private @Nullable String previous;
    private Function<DecisionChannel, ProposalState> answer = via -> new ProposalState.Pending();
    private DecisionChannel via = DecisionChannel.CHAT;
    private @Nullable Long version;

    private RuleProposalFixture() {}

    public static RuleProposalFixture create() {
        return new RuleProposalFixture();
    }

    /** As a store gives it back, with version 0. */
    public RuleProposalFixture withId(String id) {
        this.id = id;
        this.version = 0L;
        return this;
    }

    public RuleProposalFixture withCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
        return this;
    }

    public RuleProposalFixture withSource(ProposalSource source) {
        this.source = source;
        return this;
    }

    public RuleProposalFixture withEvidence(String evidence) {
        this.evidence = evidence;
        return this;
    }

    public RuleProposalFixture withEvidenceCount(int evidenceCount) {
        this.evidenceCount = evidenceCount;
        return this;
    }

    public RuleProposalFixture withChange(RuleChange change) {
        this.change = change;
        return this;
    }

    public RuleProposalFixture withPrevious(String previous) {
        this.previous = previous;
        return this;
    }

    /** Answered in the UI rather than in the chat. */
    public RuleProposalFixture answeredInUi() {
        this.via = DecisionChannel.UI;
        return this;
    }

    /** Rejected at {@code at} with the user's {@code reason}. */
    public RuleProposalFixture rejected(Instant at, String reason) {
        this.answer = channel -> new ProposalState.Rejected(new Decision(at, channel, reason));
        return this;
    }

    /** Accepted at {@code at} with the words "yes", applied to {@code appliedTo}. */
    public RuleProposalFixture accepted(Instant at, long appliedTo) {
        this.answer = channel -> new ProposalState.Accepted(new Decision(at, channel, "yes"), appliedTo);
        return this;
    }

    /** Accepted at {@code at} with the words "yes" and the rules holding the change already. */
    public RuleProposalFixture acceptedInPlace(Instant at) {
        this.answer = channel -> new ProposalState.AlreadyInPlace(new Decision(at, channel, "yes"));
        return this;
    }

    /** Accepted at {@code at} without words after its rule had changed otherwise: nothing applied. */
    public RuleProposalFixture outdated(Instant at) {
        this.answer = channel -> new ProposalState.Outdated(new Decision(at, channel, null));
        return this;
    }

    public RuleProposal build() {
        return new RuleProposal(
                id, createdAt, source, evidence, evidenceCount, change, previous, answer.apply(via), version);
    }
}
