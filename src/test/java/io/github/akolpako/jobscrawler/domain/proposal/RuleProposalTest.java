package io.github.akolpako.jobscrawler.domain.proposal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.domain.fixture.RuleProposalFixture;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class RuleProposalTest {

    private static final Instant AT = Instant.parse("2026-11-22T08:00:00Z");
    private static final Decision IN_CHAT = new Decision(AT, DecisionChannel.CHAT, null);

    @Test
    void propose_change_waitsForTheUser() {
        RuleProposal proposal =
                RuleProposal.propose(AT, ProposalSource.OTHER_MARKS, " 4 marks ", 4, RuleProposalFixture.ADD_CLEARANCE);

        assertThat(proposal)
                .extracting(RuleProposal::status, RuleProposal::evidence, RuleProposal::id)
                .containsExactly(ProposalStatus.PENDING, "4 marks", null);
    }

    @Test
    void propose_noEvidence_isRefused() {
        assertThatThrownBy(() -> RuleProposal.propose(
                        AT, ProposalSource.OTHER_MARKS, "4 marks", 0, RuleProposalFixture.ADD_CLEARANCE))
                .isInstanceOf(InvalidValueException.class)
                .hasMessage("evidenceCount must be at least 1");
    }

    @Nested
    class Decide {

        @Test
        void reject_withReason_keepsTheWords() {
            RuleProposal rejected = RuleProposalFixture.create()
                    .withId("p1")
                    .build()
                    .reject(new Decision(AT, DecisionChannel.CHAT, "Clearance is fine"));

            assertThat(rejected.state())
                    .isEqualTo(new ProposalState.Rejected(new Decision(AT, DecisionChannel.CHAT, "Clearance is fine")));
        }

        @Test
        void reject_withoutReason_isRefused() {
            RuleProposal pending = RuleProposalFixture.create().withId("p1").build();

            assertThatThrownBy(() -> pending.reject(IN_CHAT))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("A rejection needs the user's reason, in the user's words");
        }

        @Test
        void accept_decidedAlready_isRefused() {
            RuleProposal accepted =
                    RuleProposalFixture.create().withId("p1").accepted(AT, 3).build();

            assertThatThrownBy(() -> accepted.accept(IN_CHAT, 4))
                    .isInstanceOf(IllegalTransitionException.class)
                    .hasMessage("Proposal p1 is accepted already");
        }

        @Test
        void acceptInPlace_pending_isAcceptedWithoutVersion() {
            RuleProposal accepted =
                    RuleProposalFixture.create().withId("p1").build().acceptInPlace(IN_CHAT);

            assertThat(accepted)
                    .extracting(RuleProposal::status, RuleProposal::state)
                    .containsExactly(ProposalStatus.ACCEPTED, new ProposalState.AlreadyInPlace(IN_CHAT));
        }

        @Test
        void outdate_pending_recordsTheAnswer() {
            RuleProposal outdated =
                    RuleProposalFixture.create().withId("p1").build().outdate(IN_CHAT);

            assertThat(outdated.state()).isEqualTo(new ProposalState.Outdated(IN_CHAT));
        }
    }

    @Nested
    class Repeat {

        @Test
        void previousOf_nothingBefore_isEmpty() {
            assertThat(RuleProposal.previousOf(List.of(), 3)).isEmpty();
        }

        @Test
        void previousOf_pending_isRefused() {
            List<RuleProposal> sameChange =
                    List.of(RuleProposalFixture.create().withId("p1").build());

            assertThatThrownBy(() -> RuleProposal.previousOf(sameChange, 30))
                    .isInstanceOf(IllegalTransitionException.class)
                    .hasMessage("Proposal p1 of the same change waits for the user's answer");
        }

        @ParameterizedTest
        @ValueSource(ints = {3, 4, 5})
        void previousOf_rejectedAndEvidenceBelowDouble_isRefused(int evidenceCount) {
            List<RuleProposal> sameChange = List.of(RuleProposalFixture.create()
                    .withId("p1")
                    .rejected(AT, "Not a requirement")
                    .build());

            assertThatThrownBy(() -> RuleProposal.previousOf(sameChange, evidenceCount))
                    .isInstanceOf(IllegalTransitionException.class)
                    .hasMessage("The user rejected this change in proposal p1 on evidence 3; propose it again when "
                            + "the evidence reaches 6, not at " + evidenceCount);
        }

        @ParameterizedTest
        @ValueSource(ints = {6, 10})
        void previousOf_rejectedAndEvidenceDoubled_refersToTheRejection(int evidenceCount) {
            List<RuleProposal> sameChange = List.of(RuleProposalFixture.create()
                    .withId("p1")
                    .rejected(AT, "Not a requirement")
                    .build());

            assertThat(RuleProposal.previousOf(sameChange, evidenceCount)).contains("p1");
        }

        @Test
        void previousOf_rejectedTwice_comparesWithTheLast() {
            List<RuleProposal> sameChange = List.of(
                    RuleProposalFixture.create()
                            .withId("p1")
                            .withCreatedAt(Instant.parse("2026-11-10T08:00:00Z"))
                            .rejected(AT, "No")
                            .build(),
                    RuleProposalFixture.create()
                            .withId("p2")
                            .withCreatedAt(Instant.parse("2026-11-20T08:00:00Z"))
                            .withEvidenceCount(6)
                            .rejected(AT, "Still no")
                            .build());

            assertThat(RuleProposal.previousOf(sameChange, 12)).contains("p2");
        }

        @Test
        void previousOf_acceptedBefore_isEmpty() {
            List<RuleProposal> sameChange = List.of(
                    RuleProposalFixture.create().withId("p1").accepted(AT, 2).build());

            assertThat(RuleProposal.previousOf(sameChange, 1)).isEmpty();
        }
    }
}
