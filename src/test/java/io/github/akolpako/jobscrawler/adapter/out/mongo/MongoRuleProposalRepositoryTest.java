package io.github.akolpako.jobscrawler.adapter.out.mongo;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.EmbeddedMongoConfiguration;
import io.github.akolpako.jobscrawler.application.port.out.proposal.RuleProposalRepository;
import io.github.akolpako.jobscrawler.application.port.out.proposal.RuleProposalRepositoryContract;
import io.github.akolpako.jobscrawler.domain.fixture.RuleProposalFixture;
import io.github.akolpako.jobscrawler.domain.proposal.ChangeOp;
import io.github.akolpako.jobscrawler.domain.proposal.RuleChange;
import io.github.akolpako.jobscrawler.domain.proposal.RuleProposal;
import io.github.akolpako.jobscrawler.domain.proposal.RuleTarget;
import io.github.akolpako.jobscrawler.domain.proposal.RuleValue;
import java.time.Instant;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.mongodb.test.autoconfigure.DataMongoTest;
import org.springframework.context.annotation.Import;

@DataMongoTest
@Import({EmbeddedMongoConfiguration.class, MongoIndexes.class, MongoRuleProposalRepository.class, StoredDocuments.class
})
class MongoRuleProposalRepositoryTest extends RuleProposalRepositoryContract {

    private static final Instant DECIDED_AT = Instant.parse("2026-11-21T08:00:00Z");
    private static final RuleChange MARK_CLEARANCE = RuleChange.of(
            RuleTarget.HARD_RULE,
            ChangeOp.UPDATE,
            "office",
            new RuleValue.HardRuleValue("office", "Office", null, "Office days not stated", null),
            new RuleValue.HardRuleValue(null, "Office", "Five office days", "Office days not stated", null));
    private static final RuleChange DROP_REMOTE_MINUS = RuleChange.of(
            RuleTarget.MINUS,
            ChangeOp.REMOVE,
            "3",
            new RuleValue.ScoredRuleValue(3, "Commute: 3 office days outside the home city", -1, "Commute"),
            null);

    @Autowired
    private MongoRuleProposalRepository repository;

    @Autowired
    private StoredDocuments documents;

    @Override
    protected RuleProposalRepository repository() {
        return repository;
    }

    @Test
    void insert_titleWord_storesItAsString() {
        RuleProposal stored = repository.insert(RuleProposalFixture.create()
                .withChange(RuleProposalFixture.DROP_ENTWICKLER)
                .build());

        documents
                .assertThat(RuleProposalDocument.COLLECTION, stored.id())
                .hasField("change.target", "title_pass")
                .hasField("change.op", "remove")
                .hasField("change.key", "entwickler")
                .hasField("change.before", "entwickler")
                .hasField("status", "pending")
                .hasField("source", "reject_reasons")
                .hasNoFields("change.after", "decidedAt", "decidedVia", "reason", "appliedTo", "previous");
    }

    @Test
    void insert_hardRuleToAdd_storesRuleWithoutKey() {
        RuleProposal stored = repository.insert(RuleProposalFixture.create().build());

        documents
                .assertThat(RuleProposalDocument.COLLECTION, stored.id())
                .hasField("change.after.label", "Security clearance")
                .hasField("change.after.fail", "Swiss security clearance required")
                .hasNoFields("change.key", "change.before", "change.after.key", "change.after.unclear");
    }

    @Test
    void update_accepted_storesDecisionAndVersionApplied() {
        RuleProposal stored = repository.insert(RuleProposalFixture.create().build());

        repository.update(RuleProposalFixture.create()
                .withId(stored.id())
                .accepted(DECIDED_AT, 4)
                .build());

        documents
                .assertThat(RuleProposalDocument.COLLECTION, stored.id())
                .hasField("status", "accepted")
                .hasField("decidedVia", "chat")
                .hasField("reason", "yes")
                .hasField("appliedTo", 4L)
                .hasField("version", 1L)
                .hasFields("decidedAt");
    }

    @Test
    void update_acceptedInPlace_storesTheMarkWithoutVersionApplied() {
        RuleProposal stored = repository.insert(RuleProposalFixture.create().build());
        RuleProposal inPlace = RuleProposalFixture.create()
                .withId(stored.id())
                .acceptedInPlace(DECIDED_AT)
                .build();

        RuleProposal updated = repository.update(inPlace);

        documents
                .assertThat(RuleProposalDocument.COLLECTION, stored.id())
                .hasField("status", "accepted")
                .hasField("alreadyInPlace", true)
                .hasNoFields("appliedTo");
        assertThat(repository.findById(stored.id())).contains(updated);
    }

    @ParameterizedTest
    @MethodSource("changes")
    void findById_change_readsItBack(RuleChange change) {
        RuleProposal stored = repository.insert(RuleProposalFixture.create()
                .withChange(change)
                .rejected(DECIDED_AT, "Not now")
                .withPrevious("6744b0f0c0ffee0000000001")
                .build());

        assertThat(repository.findById(stored.id())).contains(stored);
    }

    static Stream<RuleChange> changes() {
        return Stream.of(
                RuleProposalFixture.ADD_CLEARANCE,
                RuleProposalFixture.HEAVIER_CONSULTING,
                RuleProposalFixture.DROP_ENTWICKLER,
                RuleProposalFixture.OVERRIDE_KOTLIN,
                MARK_CLEARANCE,
                DROP_REMOTE_MINUS);
    }
}
