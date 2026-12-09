package io.github.akolpako.jobscrawler.adapter.out.mongo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.EmbeddedMongoConfiguration;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoCriteriaRepository;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoSettingsRepository;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.ManageCriteriaUseCase;
import io.github.akolpako.jobscrawler.application.port.in.proposal.ManageRuleProposalsUseCase;
import io.github.akolpako.jobscrawler.application.port.in.proposal.ProposalAnswer;
import io.github.akolpako.jobscrawler.application.port.in.proposal.ProposalDraft;
import io.github.akolpako.jobscrawler.domain.config.Settings;
import io.github.akolpako.jobscrawler.domain.config.TitleRules;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Rule;
import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import io.github.akolpako.jobscrawler.domain.fixture.CriteriaFixture;
import io.github.akolpako.jobscrawler.domain.fixture.RuleProposalFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SettingsFixture;
import io.github.akolpako.jobscrawler.domain.proposal.DecisionChannel;
import io.github.akolpako.jobscrawler.domain.proposal.ProposalSource;
import io.github.akolpako.jobscrawler.domain.proposal.ProposalStatus;
import io.github.akolpako.jobscrawler.domain.proposal.RuleChange;
import io.github.akolpako.jobscrawler.domain.proposal.RuleProposal;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@SpringBootTest
@Import({EmbeddedMongoConfiguration.class, StoredDocuments.class})
class RuleProposalIntegrationTest {

    private static final Instant CRITERIA_SAVED_AT = Instant.parse("2026-11-01T08:00:00Z");
    private static final ProposalAnswer YES = new ProposalAnswer(true, DecisionChannel.CHAT, "Yes");

    @Autowired
    private ManageRuleProposalsUseCase proposals;

    @Autowired
    private MongoCriteriaRepository criteria;

    @Autowired
    private ManageCriteriaUseCase criteriaUseCase;

    @Autowired
    private MongoSettingsRepository settings;

    @Autowired
    private StoredDocuments documents;

    @BeforeEach
    void configure() {
        settings.save(SettingsFixture.create().build());
        criteria.insert(CriteriaFixture.create().firstVersion(CRITERIA_SAVED_AT));
    }

    private RuleProposal propose(RuleChange change, int evidenceCount) {
        return proposals.create(
                new ProposalDraft(ProposalSource.TITLE_AUDIT, "No title passes only by it", evidenceCount, change));
    }

    @Test
    void create_change_storesItPending() {
        RuleProposal created = propose(RuleProposalFixture.DROP_ENTWICKLER, 12);

        documents
                .assertThat(RuleProposalDocument.COLLECTION, created.id())
                .hasField("status", "pending")
                .hasField("source", "title_audit")
                .hasField("evidenceCount", 12)
                .hasField("version", 0L);
    }

    @Test
    void create_samePending_isRefused() {
        propose(RuleProposalFixture.DROP_ENTWICKLER, 12);

        assertThatThrownBy(() -> propose(RuleProposalFixture.DROP_ENTWICKLER, 30))
                .isInstanceOf(IllegalTransitionException.class);
    }

    @Test
    void create_afterRejectionWithDoubleEvidence_refersToIt() {
        RuleProposal rejected = propose(RuleProposalFixture.DROP_ENTWICKLER, 12);
        proposals.decide(rejected.id(), new ProposalAnswer(false, DecisionChannel.CHAT, "Keep it"));

        RuleProposal again = propose(RuleProposalFixture.DROP_ENTWICKLER, 24);

        assertThat(again.previous()).isEqualTo(rejected.id());
    }

    @Test
    void decide_acceptedMinus_savesNextCriteriaVersion() {
        RuleProposal proposal = propose(RuleProposalFixture.HEAVIER_CONSULTING, 4);

        proposals.decide(proposal.id(), YES);

        assertThat(criteria.findActive())
                .get()
                .extracting(
                        CriteriaVersion::version,
                        version -> version.criteria().minus().get(1))
                .containsExactly(2, new Rule(2, "Consulting or body leasing", -5));
        documents
                .assertThat(RuleProposalDocument.COLLECTION, proposal.id())
                .hasField("status", "accepted")
                .hasField("appliedTo", 2L)
                .hasField("decidedVia", "chat")
                .hasField("reason", "Yes");
    }

    @Test
    void decide_acceptedTitleWord_savesTheSettings() {
        RuleProposal proposal = propose(RuleProposalFixture.DROP_ENTWICKLER, 12);

        proposals.decide(proposal.id(), YES);

        assertThat(settings.find())
                .get()
                .extracting(Settings::titleRules)
                .isEqualTo(new TitleRules(List.of("java"), List.of("junior"), List.of("java")));
    }

    @Test
    void decide_acceptedAfterWordGone_isAcceptedInPlaceWithoutSaving() {
        RuleProposal proposal = propose(RuleProposalFixture.DROP_ENTWICKLER, 12);
        Settings stored = settings.find().orElseThrow();
        settings.save(stored.withTitleRules(new TitleRules(List.of("java"), List.of(), List.of())));

        proposals.decide(proposal.id(), YES);

        assertThat(settings.find()).get().extracting(Settings::version).isEqualTo(1L);
        documents
                .assertThat(RuleProposalDocument.COLLECTION, proposal.id())
                .hasField("status", "accepted")
                .hasField("alreadyInPlace", true)
                .hasNoFields("appliedTo");
    }

    @Test
    void decide_acceptedAfterMinusChangedOtherwise_isOutdated() {
        RuleProposal proposal = propose(RuleProposalFixture.HEAVIER_CONSULTING, 4);
        criteriaUseCase.save(
                CriteriaFixture.create()
                        .withMinus(new Rule(1, "Low ceiling", -2), new Rule(2, "Consulting", -3))
                        .build(),
                false);

        RuleProposal decided = proposals.decide(proposal.id(), YES);

        assertThat(decided.status()).isEqualTo(ProposalStatus.OUTDATED);
        assertThat(criteria.findActive())
                .get()
                .extracting(CriteriaVersion::version)
                .isEqualTo(2);
        documents
                .assertThat(RuleProposalDocument.COLLECTION, proposal.id())
                .hasField("status", "outdated")
                .hasNoFields("appliedTo", "alreadyInPlace");
    }
}
