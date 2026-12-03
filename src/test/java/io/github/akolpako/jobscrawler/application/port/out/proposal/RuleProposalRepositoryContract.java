package io.github.akolpako.jobscrawler.application.port.out.proposal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.fixture.RuleProposalFixture;
import io.github.akolpako.jobscrawler.domain.proposal.Decision;
import io.github.akolpako.jobscrawler.domain.proposal.DecisionChannel;
import io.github.akolpako.jobscrawler.domain.proposal.ProposalStatus;
import io.github.akolpako.jobscrawler.domain.proposal.RuleProposal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

public abstract class RuleProposalRepositoryContract {

    private static final Instant EARLIER = Instant.parse("2026-11-18T08:00:00Z");
    private static final Instant LATER = Instant.parse("2026-11-21T08:00:00Z");

    protected abstract RuleProposalRepository repository();

    @Test
    void insert_proposal_isFoundWithIdAndFirstVersion() {
        RuleProposal stored = repository().insert(RuleProposalFixture.create().build());

        assertThat(repository().findById(stored.id())).contains(stored);
        assertThat(stored)
                .usingRecursiveComparison()
                .ignoringFields("id")
                .isEqualTo(RuleProposalFixture.create().withId("any").build());
    }

    @Test
    void findById_unknown_isEmpty() {
        assertThat(repository().findById("6744b0f0c0ffee0000000000")).isEmpty();
    }

    @Test
    void insert_secondPendingOfSameChange_throwsDuplicate() {
        repository().insert(RuleProposalFixture.create().build());

        assertThatThrownBy(() -> repository()
                        .insert(RuleProposalFixture.create()
                                .withEvidenceCount(9)
                                .build()))
                .isInstanceOf(DuplicateProposalException.class);
    }

    @Test
    void insert_sameChangeAfterRejection_isStored() {
        repository()
                .insert(RuleProposalFixture.create()
                        .rejected(LATER, "Not a real requirement")
                        .build());

        RuleProposal stored = repository()
                .insert(RuleProposalFixture.create().withEvidenceCount(6).build());

        assertThat(repository().findByChange(RuleProposalFixture.ADD_CLEARANCE.fingerprint()))
                .extracting(RuleProposal::status)
                .containsExactlyInAnyOrder(ProposalStatus.REJECTED, ProposalStatus.PENDING);
        assertThat(stored.status()).isEqualTo(ProposalStatus.PENDING);
    }

    @Test
    void update_currentVersion_storesDecisionWithNextVersion() {
        RuleProposal stored = repository().insert(RuleProposalFixture.create().build());
        RuleProposal rejected = repository()
                .insert(RuleProposalFixture.create()
                        .withChange(RuleProposalFixture.OVERRIDE_KOTLIN)
                        .build());

        RuleProposal updated =
                repository().update(rejected.reject(new Decision(LATER, DecisionChannel.UI, "Kotlin is not Java")));

        assertThat(updated.version()).isEqualTo(1L);
        assertThat(repository().findById(rejected.id())).contains(updated);
        assertThat(repository().findById(stored.id())).contains(stored);
    }

    @Test
    void update_staleVersion_throwsConcurrentUpdate() {
        RuleProposal stored = repository().insert(RuleProposalFixture.create().build());
        repository().update(stored.accept(new Decision(LATER, DecisionChannel.CHAT, null), 2));

        assertThatThrownBy(() -> repository().update(stored.outdate(new Decision(LATER, DecisionChannel.CHAT, null))))
                .isInstanceOf(ConcurrentUpdateException.class);
    }

    @Test
    void findByChange_otherChange_isLeftOut() {
        repository().insert(RuleProposalFixture.create().build());

        assertThat(repository().findByChange(RuleProposalFixture.OVERRIDE_KOTLIN.fingerprint()))
                .isEmpty();
    }

    @Test
    void findAll_statuses_givesThoseNewestFirst() {
        RuleProposal older = repository()
                .insert(RuleProposalFixture.create().withCreatedAt(EARLIER).build());
        RuleProposal newer = repository()
                .insert(RuleProposalFixture.create()
                        .withCreatedAt(LATER)
                        .withChange(RuleProposalFixture.OVERRIDE_KOTLIN)
                        .build());
        repository()
                .insert(RuleProposalFixture.create()
                        .withChange(RuleProposalFixture.DROP_ENTWICKLER)
                        .accepted(LATER, 4)
                        .build());

        List<RuleProposal> pending = repository().findAll(List.of(ProposalStatus.PENDING), 10);

        assertThat(pending).containsExactly(newer, older);
    }

    @Test
    void findAll_noStatusAndLimit_givesNewestUpToLimit() {
        repository().insert(RuleProposalFixture.create().withCreatedAt(EARLIER).build());
        RuleProposal newer = repository()
                .insert(RuleProposalFixture.create()
                        .withCreatedAt(LATER)
                        .withChange(RuleProposalFixture.OVERRIDE_KOTLIN)
                        .build());

        assertThat(repository().findAll(List.of(), 1)).containsExactly(newer);
    }

    @Test
    void countPending_answeredAmongThem_countsOnlyWaiting() {
        repository().insert(RuleProposalFixture.create().build());
        repository()
                .insert(RuleProposalFixture.create()
                        .withChange(RuleProposalFixture.DROP_ENTWICKLER)
                        .accepted(LATER, 4)
                        .build());

        assertThat(repository().countPending()).isEqualTo(1);
    }
}
