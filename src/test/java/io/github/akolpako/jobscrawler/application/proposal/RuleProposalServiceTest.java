package io.github.akolpako.jobscrawler.application.proposal;

import static io.github.akolpako.jobscrawler.application.fake.StoredVacancies.store;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.collect.SourceAdapters;
import io.github.akolpako.jobscrawler.application.collect.SourceUsage;
import io.github.akolpako.jobscrawler.application.config.ConfigurationService;
import io.github.akolpako.jobscrawler.application.evaluation.CriteriaService;
import io.github.akolpako.jobscrawler.application.fake.FakeCriteriaRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeLimitResets;
import io.github.akolpako.jobscrawler.application.fake.FakePlaceRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeRequestBudget;
import io.github.akolpako.jobscrawler.application.fake.FakeRuleProposalRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeRunRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSourceConfigRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeVacancyRepository;
import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.application.port.in.proposal.ProposalAnswer;
import io.github.akolpako.jobscrawler.application.port.in.proposal.ProposalDraft;
import io.github.akolpako.jobscrawler.application.port.in.proposal.UnknownProposalException;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import io.github.akolpako.jobscrawler.domain.assertion.VacancyAssert;
import io.github.akolpako.jobscrawler.domain.config.Settings;
import io.github.akolpako.jobscrawler.domain.config.TitleRules;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.HardRule;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Rule;
import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import io.github.akolpako.jobscrawler.domain.fixture.CriteriaFixture;
import io.github.akolpako.jobscrawler.domain.fixture.RuleProposalFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.proposal.ChangeOp;
import io.github.akolpako.jobscrawler.domain.proposal.Decision;
import io.github.akolpako.jobscrawler.domain.proposal.DecisionChannel;
import io.github.akolpako.jobscrawler.domain.proposal.ProposalSource;
import io.github.akolpako.jobscrawler.domain.proposal.ProposalState;
import io.github.akolpako.jobscrawler.domain.proposal.ProposalStatus;
import io.github.akolpako.jobscrawler.domain.proposal.RuleChange;
import io.github.akolpako.jobscrawler.domain.proposal.RuleProposal;
import io.github.akolpako.jobscrawler.domain.proposal.RuleTarget;
import io.github.akolpako.jobscrawler.domain.proposal.RuleValue;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class RuleProposalServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-22T08:00:00Z");
    private static final Instant CRITERIA_SAVED_AT = Instant.parse("2026-11-01T08:00:00Z");
    private static final ProposalAnswer YES = new ProposalAnswer(true, DecisionChannel.CHAT, "Yes, add it");
    private static final HardRule CLEARANCE =
            new HardRule("security_clearance", "Security clearance", "Swiss security clearance required", null, null);

    private static final RuleChange JUNIOR_PREFIX = RuleChange.of(
            RuleTarget.TITLE_FAIL,
            ChangeOp.UPDATE,
            "junior",
            new RuleValue.TitleWord("junior"),
            new RuleValue.TitleWord("junior*"));

    private final MutableClock clock = new MutableClock(NOW);
    private final FakeRuleProposalRepository proposals = new FakeRuleProposalRepository();
    private final FakeCriteriaRepository criteria = new FakeCriteriaRepository();
    private final FakeSettingsRepository settings = new FakeSettingsRepository();
    private final FakeVacancyRepository vacancies = new FakeVacancyRepository();
    private final CriteriaService criteriaService =
            new CriteriaService(criteria, settings, vacancies, new PipelineClock(settings, clock));
    private final RuleProposalService service =
            new RuleProposalService(proposals, criteriaService, configurationService(), clock);

    private ConfigurationService configurationService() {
        return new ConfigurationService(
                settings,
                new FakeSourceConfigRepository(),
                new SourceAdapters(List.of()),
                new SourceUsage(
                        new FakeRunRepository(),
                        new FakeRequestBudget(),
                        new FakeLimitResets(),
                        new PipelineClock(settings, clock),
                        vacancies),
                new FakePlaceRepository());
    }

    @BeforeEach
    void configure() {
        settings.save(SettingsFixture.create().build());
        criteria.insert(CriteriaFixture.create().firstVersion(CRITERIA_SAVED_AT));
    }

    private static ProposalDraft draft(RuleChange change, int evidenceCount) {
        return new ProposalDraft(
                ProposalSource.REJECT_REASONS,
                "3 of 5 rejections in 30 days were for a required " + "security clearance",
                evidenceCount,
                change);
    }

    @Nested
    class Create {

        @Test
        void create_fittingChange_storesItPending() {
            RuleProposal created = service.create(draft(RuleProposalFixture.ADD_CLEARANCE, 3));

            assertThat(proposals.get(created.id()))
                    .usingRecursiveComparison()
                    .ignoringFields("id", "createdAt")
                    .isEqualTo(RuleProposalFixture.create().withId("any").build());
        }

        @Test
        void create_sameChangePending_isRefused() {
            service.create(draft(RuleProposalFixture.ADD_CLEARANCE, 3));

            assertThatThrownBy(() -> service.create(draft(RuleProposalFixture.ADD_CLEARANCE, 9)))
                    .isInstanceOf(IllegalTransitionException.class)
                    .hasMessage("Proposal proposal-001 of the same change waits for the user's answer");
        }

        @Test
        void create_rejectedAndEvidenceGrewLittle_isRefused() {
            proposals.insert(RuleProposalFixture.create()
                    .rejected(NOW, "Clearance is no problem")
                    .build());

            assertThatThrownBy(() -> service.create(draft(RuleProposalFixture.ADD_CLEARANCE, 5)))
                    .isInstanceOf(IllegalTransitionException.class)
                    .hasMessageStartingWith("The user rejected this change in proposal proposal-001 on evidence 3");
        }

        @Test
        void create_rejectedAndEvidenceDoubled_refersToTheRejection() {
            RuleProposal rejected = proposals.insert(RuleProposalFixture.create()
                    .rejected(NOW, "Clearance is no problem")
                    .build());

            RuleProposal created = service.create(draft(RuleProposalFixture.ADD_CLEARANCE, 6));

            assertThat(created)
                    .extracting(RuleProposal::status, RuleProposal::previous)
                    .containsExactly(ProposalStatus.PENDING, rejected.id());
        }

        @Test
        void create_beforeNotAsNow_isRefused() {
            criteriaService.save(
                    CriteriaFixture.create()
                            .withMinus(new Rule(1, "Low ceiling", -2), new Rule(2, "Consulting", -3))
                            .build(),
                    false);

            assertThatThrownBy(() -> service.create(draft(RuleProposalFixture.HEAVIER_CONSULTING, 3)))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessageStartingWith("The change does not fit the rules as they are now");
        }
    }

    @Nested
    class Accept {

        @Test
        void decide_acceptedHardRule_savesNewCriteriaVersion() {
            RuleProposal proposal =
                    proposals.insert(RuleProposalFixture.create().build());

            RuleProposal decided = service.decide(proposal.id(), YES);

            assertThat(decided.state())
                    .isEqualTo(new ProposalState.Accepted(new Decision(NOW, DecisionChannel.CHAT, "Yes, add it"), 2));
            assertThat(criteria.findActive())
                    .get()
                    .extracting(
                            CriteriaVersion::version,
                            version -> version.criteria()
                                    .hardRule("security_clearance")
                                    .orElseThrow())
                    .containsExactly(2, CLEARANCE);
        }

        @Test
        void decide_acceptedHardRule_sendsEvaluatedVacanciesBack() {
            Vacancy passed = store(
                    vacancies, VacancyFixture.create().withIdAndSource("a1").passed(1));
            RuleProposal proposal =
                    proposals.insert(RuleProposalFixture.create().build());

            service.decide(proposal.id(), YES);

            VacancyAssert.assertThat(vacancies.get(passed)).hasStatus(VacancyStatus.FETCHED);
        }

        @Test
        void decide_acceptedTitleWord_savesTheSettings() {
            RuleProposal proposal = proposals.insert(RuleProposalFixture.create()
                    .withChange(RuleProposalFixture.DROP_ENTWICKLER)
                    .build());

            RuleProposal decided = service.decide(proposal.id(), YES);

            assertThat(settings.find())
                    .get()
                    .extracting(Settings::titleRules, Settings::version)
                    .containsExactly(new TitleRules(List.of("java"), List.of("junior"), List.of("java")), 1L);
            assertThat(decided.state())
                    .isInstanceOf(ProposalState.Accepted.class)
                    .extracting(state -> ((ProposalState.Accepted) state).appliedTo())
                    .isEqualTo(1L);
        }

        @Test
        void decide_acceptedAfterRuleChanged_isOutdatedAndAppliesNothing() {
            RuleProposal proposal = proposals.insert(RuleProposalFixture.create()
                    .withChange(RuleProposalFixture.HEAVIER_CONSULTING)
                    .build());
            criteriaService.save(
                    CriteriaFixture.create()
                            .withMinus(new Rule(1, "Low ceiling", -2), new Rule(2, "Consulting", -3))
                            .build(),
                    false);

            RuleProposal decided = service.decide(proposal.id(), YES);

            assertThat(decided.state())
                    .isEqualTo(new ProposalState.Outdated(new Decision(NOW, DecisionChannel.CHAT, "Yes, add it")));
            assertThat(criteria.findActive())
                    .get()
                    .extracting(CriteriaVersion::version)
                    .isEqualTo(2);
        }

        @Test
        void decide_acceptedWordAddedSince_isAcceptedInPlaceWithoutSaving() {
            RuleProposal proposal = proposals.insert(RuleProposalFixture.create()
                    .withChange(RuleProposalFixture.OVERRIDE_KOTLIN)
                    .build());
            settings.replace(SettingsFixture.create()
                    .withTitleRules(new TitleRules(List.of("java"), List.of(), List.of("Kotlin")))
                    .build());

            RuleProposal decided = service.decide(proposal.id(), YES);

            assertThat(decided.state())
                    .isEqualTo(
                            new ProposalState.AlreadyInPlace(new Decision(NOW, DecisionChannel.CHAT, "Yes, add it")));
            assertThat(settings.find()).get().extracting(Settings::version).isEqualTo(1L);
        }

        @Test
        void decide_acceptedMinusChangedSoSince_isInPlaceAndSendsNothingBack() {
            Vacancy passed = store(
                    vacancies, VacancyFixture.create().withIdAndSource("a1").passed(1));
            RuleProposal proposal = proposals.insert(RuleProposalFixture.create()
                    .withChange(RuleProposalFixture.HEAVIER_CONSULTING)
                    .build());
            criteriaService.save(
                    CriteriaFixture.create()
                            .withMinus(new Rule(1, "Low ceiling", -2), new Rule(2, "Consulting or body leasing", -5))
                            .build(),
                    false);

            RuleProposal decided = service.decide(proposal.id(), YES);

            assertThat(decided.state()).isInstanceOf(ProposalState.AlreadyInPlace.class);
            assertThat(criteria.findActive())
                    .get()
                    .extracting(CriteriaVersion::version)
                    .isEqualTo(2);
            VacancyAssert.assertThat(vacancies.get(passed)).hasStatus(VacancyStatus.PASSED);
        }

        @Test
        void decide_acceptedWordReplacedOtherwise_isOutdated() {
            RuleProposal proposal = proposals.insert(
                    RuleProposalFixture.create().withChange(JUNIOR_PREFIX).build());
            settings.replace(SettingsFixture.create()
                    .withTitleRules(new TitleRules(List.of("java"), List.of("intern"), List.of()))
                    .build());

            RuleProposal decided = service.decide(proposal.id(), YES);

            assertThat(decided.status()).isEqualTo(ProposalStatus.OUTDATED);
        }

        @Test
        void decide_decidedAlready_isRefused() {
            RuleProposal proposal = proposals.insert(
                    RuleProposalFixture.create().accepted(NOW, 2).build());

            assertThatThrownBy(() -> service.decide(proposal.id(), YES))
                    .isInstanceOf(IllegalTransitionException.class)
                    .hasMessage("Proposal proposal-001 is accepted already");
        }
    }

    @Nested
    class Reject {

        @Test
        void decide_rejected_keepsTheUsersWords() {
            RuleProposal proposal =
                    proposals.insert(RuleProposalFixture.create().build());

            service.decide(proposal.id(), new ProposalAnswer(false, DecisionChannel.CHAT, "Clearance is fine"));

            assertThat(proposals.get(proposal.id()).state())
                    .isEqualTo(
                            new ProposalState.Rejected(new Decision(NOW, DecisionChannel.CHAT, "Clearance is fine")));
        }

        @Test
        void decide_rejectedWithoutReason_isRefused() {
            RuleProposal proposal =
                    proposals.insert(RuleProposalFixture.create().build());

            assertThatThrownBy(
                            () -> service.decide(proposal.id(), new ProposalAnswer(false, DecisionChannel.CHAT, " ")))
                    .isInstanceOf(InvalidValueException.class);
        }

        @Test
        void decide_unknownProposal_isRefused() {
            assertThatThrownBy(() -> service.decide("proposal-404", YES))
                    .isInstanceOf(UnknownProposalException.class)
                    .hasMessage("Unknown proposal 'proposal-404'");
        }
    }

    @Test
    void list_statuses_givesThoseNewestFirst() {
        RuleProposal pending = proposals.insert(RuleProposalFixture.create().build());
        proposals.insert(RuleProposalFixture.create()
                .withChange(RuleProposalFixture.OVERRIDE_KOTLIN)
                .rejected(NOW, "No")
                .build());

        assertThat(service.list(List.of(ProposalStatus.PENDING), 10)).containsExactly(pending);
    }
}
