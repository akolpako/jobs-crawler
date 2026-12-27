package io.github.akolpako.jobscrawler.application.pipeline;

import static io.github.akolpako.jobscrawler.application.fake.StoredVacancies.store;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

import io.github.akolpako.jobscrawler.application.collect.SourceAdapters;
import io.github.akolpako.jobscrawler.application.company.CompanyFacts;
import io.github.akolpako.jobscrawler.application.company.CompanyService;
import io.github.akolpako.jobscrawler.application.company.CompanyStores;
import io.github.akolpako.jobscrawler.application.company.TakenNames;
import io.github.akolpako.jobscrawler.application.evaluation.BuiltInEvaluationService;
import io.github.akolpako.jobscrawler.application.evaluation.BuiltInJournal;
import io.github.akolpako.jobscrawler.application.evaluation.BuiltInSteps;
import io.github.akolpako.jobscrawler.application.evaluation.EvaluationGuides;
import io.github.akolpako.jobscrawler.application.evaluation.EvaluationService;
import io.github.akolpako.jobscrawler.application.evaluation.EvaluationStores;
import io.github.akolpako.jobscrawler.application.evaluation.StepSaving;
import io.github.akolpako.jobscrawler.application.evaluation.StepStores;
import io.github.akolpako.jobscrawler.application.evaluation.WaitingWork;
import io.github.akolpako.jobscrawler.application.fake.FakeApplicationRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeCollectLock;
import io.github.akolpako.jobscrawler.application.fake.FakeCompanyLogoStore;
import io.github.akolpako.jobscrawler.application.fake.FakeCompanyRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeCriteriaRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeCvRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeEvaluateLock;
import io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel;
import io.github.akolpako.jobscrawler.application.fake.FakeLimitResets;
import io.github.akolpako.jobscrawler.application.fake.FakeModelCallJournal;
import io.github.akolpako.jobscrawler.application.fake.FakeModelCatalog;
import io.github.akolpako.jobscrawler.application.fake.FakeModelSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeModelTables;
import io.github.akolpako.jobscrawler.application.fake.FakePlaceRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeProviderAccessRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeRefusalResets;
import io.github.akolpako.jobscrawler.application.fake.FakeRuleProposalRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeRunRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSourceConfigRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeTownRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeVacancyRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeVacancySource;
import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.application.fake.QueuedExecutor;
import io.github.akolpako.jobscrawler.application.model.ModelAccess;
import io.github.akolpako.jobscrawler.application.model.ProviderCheckService;
import io.github.akolpako.jobscrawler.application.model.UnknownModelsLine;
import io.github.akolpako.jobscrawler.application.place.CityPlacesService;
import io.github.akolpako.jobscrawler.application.place.PlaceStores;
import io.github.akolpako.jobscrawler.application.place.SourceCountries;
import io.github.akolpako.jobscrawler.application.place.SpellingQueue;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.BuiltInStatus;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EndedBuiltInRun;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationStage;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.FilterSubmission;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Funnel;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Funnel.BranchKey;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Funnel.StepKey;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.AgentQueue;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.BudgetSpent;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.ClosedInPreparation;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.CollectingSource;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.CvMissing;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.DuplicatesWaiting;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.EvaluationFailed;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.PlacesWaiting;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.ProposalsWaiting;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.RunFailed;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.SourceBlocked;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.SourceEmpty;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceBadge;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import io.github.akolpako.jobscrawler.application.tracker.ApplicationTally;
import io.github.akolpako.jobscrawler.application.vacancy.TranslationService;
import io.github.akolpako.jobscrawler.domain.evaluation.Band;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult.Verdict;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterVerdict;
import io.github.akolpako.jobscrawler.domain.fixture.AiSettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ApplicationFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CompanyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CvFixture;
import io.github.akolpako.jobscrawler.domain.fixture.FilterResultFixture;
import io.github.akolpako.jobscrawler.domain.fixture.Journey;
import io.github.akolpako.jobscrawler.domain.fixture.Journeys;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceAliasFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceFixture;
import io.github.akolpako.jobscrawler.domain.fixture.RuleProposalFixture;
import io.github.akolpako.jobscrawler.domain.fixture.RunFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SourceConfigFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.run.FailedTask;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunMark;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.RunTrigger;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import io.github.akolpako.jobscrawler.domain.vacancy.DuplicateLink;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class PipelineServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-15T08:00:00Z");
    private static final Instant WEEK_AGO = NOW.minus(Duration.ofDays(7));
    private static final FailedTask NO_RATING_MODEL =
            new FailedTask(AiTask.RATING, ProviderKind.ANTHROPIC, "Claude Opus 5.5");
    private static final Instant MONTH_AGO = NOW.minus(Duration.ofDays(30));

    private final Journeys journeys = new Journeys();
    private final FakeVacancyRepository vacancies = new FakeVacancyRepository();
    private final FakeRunRepository runs = new FakeRunRepository();
    private final FakeSourceConfigRepository sources = new FakeSourceConfigRepository();
    private final FakeCompanyRepository companies = new FakeCompanyRepository();
    private final FakePlaceRepository places = new FakePlaceRepository();
    private final FakeRuleProposalRepository proposals = new FakeRuleProposalRepository();
    private final FakeCriteriaRepository criteria = new FakeCriteriaRepository();
    private final FakeApplicationRepository applications = new FakeApplicationRepository();
    private final FakeCvRepository cvs = new FakeCvRepository();
    private final FakeCollectLock collectLock = new FakeCollectLock();
    private final FakeLimitResets resets = new FakeLimitResets();
    private final MutableClock clock = new MutableClock(NOW);
    private final PipelineClock pipelineClock = new PipelineClock(new FakeSettingsRepository(), clock);
    private final FakeVacancySource jobsch = new FakeVacancySource("jobsch");
    private final EvaluationService evaluation = spy(new EvaluationService(
            new EvaluationStores(vacancies, criteria, runs),
            new CompanyFacts(companies, applications, pipelineClock),
            new SpellingQueue(
                    new PlaceStores(places, vacancies, sources),
                    new FakeTownRepository().downloads(places, clock),
                    new SourceCountries(Map.of()),
                    clock),
            new CityPlacesService(places),
            clock));
    private final FakeProviderAccessRepository modelKeys = new FakeProviderAccessRepository();
    private final FakeModelSettingsRepository modelSettings = new FakeModelSettingsRepository();
    private final FakeModelTables modelTables =
            new FakeModelTables(ModelTableFixture.create().build());
    private final BuiltInEvaluationService builtIn = new BuiltInEvaluationService(
            new ModelAccess(
                    modelSettings,
                    modelKeys,
                    modelTables,
                    new ProviderCheckService(
                            modelKeys,
                            modelSettings,
                            new FakeModelCatalog(),
                            new UnknownModelsLine(modelTables),
                            clock)),
            new BuiltInSteps(
                    new WaitingWork(
                            evaluation,
                            new SpellingQueue(
                                    new PlaceStores(places, vacancies, sources),
                                    new FakeTownRepository().downloads(places, clock),
                                    new SourceCountries(Map.of()),
                                    clock)),
                    new FakeEvaluationModel(),
                    new EvaluationGuides(),
                    new StepSaving(
                            new CompanyService(
                                    new CompanyStores(companies, vacancies, applications, new FakeCompanyLogoStore()),
                                    new TakenNames(companies, new FakeSettingsRepository()),
                                    pipelineClock),
                            new TranslationService(vacancies, clock)),
                    new StepStores(criteria, new FakeSettingsRepository(), vacancies, pipelineClock)),
            new FakeEvaluateLock(),
            new BuiltInJournal(runs, new FakeRefusalResets(), clock, new FakeModelCallJournal()),
            new QueuedExecutor());
    private final PipelineService service = new PipelineService(
            vacancies,
            new StageSummaries(
                    new CollectSummary(
                            new CollectHistory(runs, resets),
                            sources,
                            collectLock,
                            new SourceAdapters(List.of(jobsch)),
                            pipelineClock),
                    new EvaluateSummary(runs, evaluation, builtIn),
                    new ReviewSummary(vacancies),
                    new ApplySummary(new ApplicationTally(applications, pipelineClock), cvs, clock)),
            new Reminders(new WaitingPlaces(places), proposals));

    @BeforeEach
    void configure() {
        criteria.insert(Journey.CRITERIA);
        sources.replace(SourceConfigFixture.create().withId("jobsch").build());
    }

    private void oneInEveryStatusAndEveryDroppedKind() {
        store(vacancies, journeys.discovered(WEEK_AGO));
        store(vacancies, journeys.discovered("Junior Software Engineer", "company-1", "Example AG", WEEK_AGO));
        store(vacancies, journeys.discovered(WEEK_AGO).companyBlocked());
        store(vacancies, journeys.discovered(WEEK_AGO).fetched());
        store(vacancies, journeys.discovered(WEEK_AGO).passed());
        store(vacancies, journeys.discovered(WEEK_AGO).filtered("language"));
        store(vacancies, journeys.discovered(WEEK_AGO).filtered("language"));
        store(vacancies, journeys.discovered(WEEK_AGO).filtered("level"));
        store(vacancies, journeys.discovered(WEEK_AGO).rated(Band.GREEN));
        store(vacancies, journeys.discovered(WEEK_AGO).rated(Band.RED));
        store(
                vacancies,
                journeys.discovered("Senior Software Engineer", "company-2", "Watched AG", WEEK_AGO)
                        .rated(Band.GREEN)
                        .watched());
        store(vacancies, journeys.discovered(WEEK_AGO).shortlisted());
        store(vacancies, journeys.discovered(WEEK_AGO).preparing());
        store(vacancies, journeys.discovered(WEEK_AGO).prepared());
        store(vacancies, journeys.discovered(WEEK_AGO).applied());
        store(vacancies, journeys.discovered(WEEK_AGO).rejected("consulting"));
        store(vacancies, journeys.discovered(WEEK_AGO).rated(Band.YELLOW).closed());
        store(vacancies, journeys.discovered(WEEK_AGO).prepared().closed());
        store(vacancies, journeys.discovered(WEEK_AGO).merged("vacancy-1"));
    }

    private static VacancyFixture linkedTo(Vacancy original, String id, DuplicateLink.Kind kind) {
        return VacancyFixture.create()
                .withIdAndSource(id)
                .withDuplicateOf(new DuplicateLink(Objects.requireNonNull(original.id()), 0.7, kind));
    }

    @Test
    void everyStatus_isStoredByTheTest() {
        oneInEveryStatusAndEveryDroppedKind();

        Set<VacancyStatus> stored =
                vacancies.findAllTraces().stream().map(trace -> trace.status()).collect(Collectors.toSet());

        assertThat(stored).isEqualTo(EnumSet.allOf(VacancyStatus.class));
    }

    @Nested
    class Stages {

        @Test
        void pipeline_everyStatus_countsEachStage() {
            oneInEveryStatusAndEveryDroppedKind();
            applications.insert(ApplicationFixture.create()
                    .withAppliedAt(LocalDate.of(2026, 11, 14))
                    .build());
            applications.insert(ApplicationFixture.create()
                    .withVacancyId("vacancy-2")
                    .withAppliedAt(LocalDate.of(2026, 10, 2))
                    .build());

            Pipeline pipeline = service.pipeline();

            assertThat(pipeline.collect())
                    .isEqualTo(new Pipeline.Collect(false, null, false, List.of(), false, 1, null, 1, 1, 1));
            assertThat(pipeline.evaluate())
                    .isEqualTo(new Pipeline.Evaluate(
                            false,
                            false,
                            1,
                            1,
                            0,
                            null,
                            4,
                            Map.of("language", 2, "level", 1),
                            Map.of("green", 6, "yellow", 2, "red", 1, "watch", 1),
                            new BuiltInStatus(
                                    BuiltInStatus.State.IDLE,
                                    null,
                                    null,
                                    0,
                                    null,
                                    null,
                                    0,
                                    BuiltInStatus.Blocker.KEY_MISSING,
                                    null,
                                    null,
                                    null)));
            assertThat(pipeline.review())
                    .isEqualTo(new Pipeline.ReviewStage(Map.of("green", 1, "yellow", 0, "red", 1), 1, 1, 1, 0));
            assertThat(pipeline.prepare()).isEqualTo(new Pipeline.Prepare(3, 1));
            assertThat(pipeline.prepare())
                    .extracting(Pipeline.Prepare::waitingForUser, Pipeline.Prepare::waitingForAgent)
                    .containsExactly(3, null);
            assertThat(pipeline.applied()).isEqualTo(new Pipeline.Applied(2, 1));
        }

        @Test
        void pipeline_everyStatus_countsOpenFromDiscoveredToPrepared() {
            oneInEveryStatusAndEveryDroppedKind();

            assertThat(service.pipeline().openVacancies()).isEqualTo(9);
        }

        @Test
        void pipeline_everyStatus_marksWhoWaits() {
            oneInEveryStatusAndEveryDroppedKind();

            Pipeline pipeline = service.pipeline();

            assertThat(pipeline.stages())
                    .extracting(Pipeline.Stage::key, Pipeline.Stage::waitingForUser, Pipeline.Stage::waitingForAgent)
                    .containsExactly(
                            tuple("collect", 0, null),
                            tuple("evaluate", 0, 2),
                            tuple("review", 2, null),
                            tuple("prepare", 3, null),
                            tuple("applied", 0, null));
        }

        @Test
        void pipeline_bandsGreenYellowRed() {
            store(vacancies, journeys.discovered(WEEK_AGO).rated(Band.RED));
            store(vacancies, journeys.discovered(WEEK_AGO).rated(Band.GREEN));

            assertThat(service.pipeline().review().byGroup().keySet()).containsExactly("green", "yellow", "red");
        }

        @Test
        void pipeline_vacancyWatchedByUser_countsAsWatchedNotInItsBand() {
            store(vacancies, journeys.discovered(WEEK_AGO).rated(Band.GREEN).watched());

            assertThat(service.pipeline().review())
                    .extracting(Pipeline.ReviewStage::byGroup, Pipeline.ReviewStage::watched)
                    .containsExactly(Map.of("green", 0, "yellow", 0, "red", 0), 1);
        }

        @Test
        void pipeline_ratedVacancyOnWatchList_countsInEvaluateAsWatchNotInItsBand() {
            store(vacancies, journeys.discovered(WEEK_AGO).rated(Band.GREEN).watched());
            store(vacancies, journeys.discovered(WEEK_AGO).rated(Band.GREEN).shortlisted());

            assertThat(service.pipeline().evaluate())
                    .extracting(Pipeline.Evaluate::ratedByGroup, Pipeline.Evaluate::rated)
                    .containsExactly(Map.of("green", 1, "yellow", 0, "red", 0, "watch", 1), 2);
        }

        @Test
        void pipeline_newAndDecidedInTheGroups_reviewCountsTheNewOnesOfEvaluate() {
            store(vacancies, journeys.discovered(WEEK_AGO).rated(Band.GREEN));
            store(vacancies, journeys.discovered(WEEK_AGO).rated(Band.GREEN).shortlisted());
            store(vacancies, journeys.discovered(WEEK_AGO).rated(Band.GREEN).watched());
            store(vacancies, journeys.discovered(WEEK_AGO).rated(Band.RED));

            Pipeline pipeline = service.pipeline();

            assertThat(pipeline.evaluate().ratedByGroup())
                    .isEqualTo(Map.of("green", 2, "yellow", 0, "red", 1, "watch", 1));
            assertThat(pipeline.review().byGroup()).isEqualTo(Map.of("green", 1, "yellow", 0, "red", 1));
            assertThat(pipeline.review().watched()).isEqualTo(1);
        }

        @Test
        void pipeline_possibleDuplicateBeforeTheUsersDecision_waitsInReview() {
            Vacancy original = store(
                    vacancies,
                    VacancyFixture.create().withIdAndSource("vacancy-1").fetched());
            store(
                    vacancies,
                    linkedTo(original, "vacancy-2", DuplicateLink.Kind.DOUBTFUL).fetched());
            store(
                    vacancies,
                    linkedTo(original, "vacancy-3", DuplicateLink.Kind.DOUBTFUL).decided(VacancyStatus.SHORTLISTED));
            store(
                    vacancies,
                    linkedTo(original, "vacancy-4", DuplicateLink.Kind.PARALLEL).fetched());

            assertThat(service.pipeline().review())
                    .extracting(Pipeline.ReviewStage::duplicates, Pipeline.ReviewStage::waitingForUser)
                    .containsExactly(1, 1);
        }

        @Test
        void pipeline_possibleDuplicateOfVacancyRejectedByTitle_waitsInReview() {
            Vacancy original = store(
                    vacancies,
                    VacancyFixture.create().withIdAndSource("vacancy-1").titleRejected("junior"));
            store(
                    vacancies,
                    linkedTo(original, "vacancy-2", DuplicateLink.Kind.DOUBTFUL).fetched());

            assertThat(service.pipeline().review().duplicates()).isOne();
        }

        @Test
        void pipeline_possibleDuplicateOfVacancyNoLongerStored_isNotCounted() {
            store(
                    vacancies,
                    VacancyFixture.create()
                            .withIdAndSource("vacancy-2")
                            .fetched()
                            .withDuplicateOf(new DuplicateLink("vacancy-gone", 0.7, DuplicateLink.Kind.DOUBTFUL)));

            assertThat(service.pipeline().review().duplicates()).isZero();
        }

        @Test
        void pipeline_filteredByCriterion_mostFirst() {
            store(vacancies, journeys.discovered(WEEK_AGO).filtered("level"));
            store(vacancies, journeys.discovered(WEEK_AGO).filtered("language"));
            store(vacancies, journeys.discovered(WEEK_AGO).filtered("language"));

            assertThat(service.pipeline().evaluate().filteredByCriterion().keySet())
                    .containsExactly("language", "level");
        }

        @Test
        void pipeline_vacancyFilteredByTwoRules_countsUnderEachRuleAndOnceFiltered() {
            store(
                    vacancies,
                    VacancyFixture.create()
                            .withIdAndSource("vacancy-2")
                            .filteredBy(
                                    List.of(
                                            FilterResultFixture.rule("employment", "Contract for 6 months"),
                                            FilterResultFixture.rule("language", "German C1 required")),
                                    1));
            store(vacancies, journeys.discovered(WEEK_AGO).filtered("language"));
            store(vacancies, journeys.discovered(WEEK_AGO).companyBlocked());

            assertThat(service.pipeline().evaluate())
                    .extracting(Pipeline.Evaluate::filtered, Pipeline.Evaluate::filteredByCriterion)
                    .containsExactly(3, Map.of("language", 2, "employment", 1));
        }

        @Test
        void pipeline_nothingStored_isIdle() {
            Pipeline pipeline = service.pipeline();

            assertThat(pipeline.stages()).allSatisfy(stage -> {
                assertThat(stage.running()).isFalse();
                assertThat(stage.problem()).isFalse();
                assertThat(stage.waitingForUser()).isZero();
            });
            assertThat(pipeline.attention()).isEmpty();
        }
    }

    @Nested
    class Collect {

        @Test
        void pipeline_collectionInProgress_isRunningWithSourceBadge() {
            collectLock.tryAcquire();
            runs.insert(RunFixture.collect().startedAt(NOW).build());

            Pipeline.Collect collect = service.pipeline().collect();

            assertThat(collect.running()).isTrue();
            assertThat(collect.sources())
                    .containsExactly(new CollectingSource("jobsch", new SourceBadge("jobsch site", "J", "#123456")));
            assertThat(collect.lastRunAt()).isEqualTo(NOW);
        }

        @Test
        void pipeline_collectionInProgress_givesItsLaunchToStop() {
            collectLock.tryAcquire();
            runs.insert(RunFixture.collect().startedAt(NOW).build());

            Pipeline.Collect collect = service.pipeline().collect();

            assertThat(collect.launchId()).isEqualTo("launch-1");
            assertThat(collect.stopping()).isFalse();
        }

        @Test
        void pipeline_everyRunningSourceAskedToStop_isStopping() {
            collectLock.tryAcquire();
            runs.insert(RunFixture.collect().startedAt(NOW).stopRequested().build());

            assertThat(service.pipeline().collect().stopping()).isTrue();
        }

        @Test
        void pipeline_oneRunningSourceNotAskedToStop_isNotStopping() {
            collectLock.tryAcquire();
            runs.insert(RunFixture.collect().startedAt(NOW).stopRequested().build());
            runs.insert(
                    RunFixture.collect().withSource("linkedin").startedAt(NOW).build());

            assertThat(service.pipeline().collect().stopping()).isFalse();
        }

        @Test
        void pipeline_runningRecordWithoutLock_isNotRunning() {
            runs.insert(RunFixture.collect().startedAt(NOW).build());

            assertThat(service.pipeline().collect())
                    .returns(false, Pipeline.Collect::running)
                    .returns(null, Pipeline.Collect::launchId);
        }

        @Test
        void pipeline_sourceWithoutAdapter_hasNoBadge() {
            collectLock.tryAcquire();
            runs.insert(
                    RunFixture.collect().withSource("linkedin").startedAt(NOW).build());

            assertThat(service.pipeline().collect().sources()).containsExactly(new CollectingSource("linkedin", null));
        }

        @Test
        void pipeline_lastRunBlocked_isProblemAndNeedsAttention() {
            Run run = runs.insert(RunFixture.collect()
                    .startedAt(NOW)
                    .withMarks(RunMark.BLOCKED)
                    .succeeded()
                    .build());

            Pipeline pipeline = service.pipeline();

            assertThat(pipeline.collect().problem()).isTrue();
            assertThat(pipeline.attention())
                    .containsExactly(new SourceBlocked(
                            "jobsch",
                            "jobsch site",
                            run.id(),
                            NOW,
                            1,
                            NOW.plus(Duration.ofMinutes(1)).plus(Duration.ofHours(6))));
        }

        @Test
        void pipeline_limitsResetAfterBlock_isNoProblem() {
            runs.insert(RunFixture.collect()
                    .startedAt(NOW)
                    .withMarks(RunMark.BLOCKED)
                    .succeeded()
                    .build());
            resets.record("jobsch", NOW.plus(Duration.ofMinutes(5)));

            Pipeline pipeline = service.pipeline();

            assertThat(pipeline.collect().problem()).isFalse();
            assertThat(pipeline.attention()).isEmpty();
        }

        @Test
        void pipeline_lastRunSpentBudget_needsAttention() {
            Run run = runs.insert(RunFixture.collect()
                    .startedAt(NOW)
                    .withMarks(RunMark.BUDGET)
                    .succeeded()
                    .build());

            assertThat(service.pipeline().attention())
                    .containsExactly(new BudgetSpent("jobsch", "jobsch site", run.id(), NOW));
        }

        @Test
        void pipeline_limitsResetAfterBudgetSpent_isNoProblem() {
            runs.insert(RunFixture.collect()
                    .startedAt(NOW)
                    .withMarks(RunMark.BUDGET)
                    .succeededAt(NOW)
                    .build());
            resets.record("jobsch", NOW.plus(Duration.ofMinutes(5)));

            Pipeline pipeline = service.pipeline();

            assertThat(pipeline.collect().problem()).isFalse();
            assertThat(pipeline.attention()).isEmpty();
        }

        @Test
        void pipeline_budgetSpentAgainAfterReset_needsAttention() {
            resets.record("jobsch", NOW.minus(Duration.ofMinutes(5)));
            Run run = runs.insert(RunFixture.collect()
                    .startedAt(NOW)
                    .withMarks(RunMark.BUDGET)
                    .succeededAt(NOW)
                    .build());

            assertThat(service.pipeline().attention())
                    .containsExactly(new BudgetSpent("jobsch", "jobsch site", run.id(), NOW));
        }

        @Test
        void pipeline_lastRunAnsweredEmpty_needsAttention() {
            Run run = runs.insert(RunFixture.collect()
                    .startedAt(NOW)
                    .withMarks(RunMark.EMPTY)
                    .succeeded()
                    .build());

            Pipeline pipeline = service.pipeline();

            assertThat(pipeline.collect().problem()).isTrue();
            assertThat(pipeline.attention()).containsExactly(new SourceEmpty("jobsch", "jobsch site", run.id(), NOW));
        }

        @Test
        void pipeline_budgetSpentYesterday_isNoProblem() {
            runs.insert(RunFixture.collect()
                    .startedAt(NOW.minus(Duration.ofDays(1)))
                    .withMarks(RunMark.BUDGET)
                    .succeeded()
                    .build());

            Pipeline pipeline = service.pipeline();

            assertThat(pipeline.collect().problem()).isFalse();
            assertThat(pipeline.attention()).isEmpty();
        }

        @Test
        void pipeline_budgetSpentLateYesterday_isNoProblem() {
            runs.insert(RunFixture.collect()
                    .startedAt(Instant.parse("2026-11-14T22:58:00Z"))
                    .withMarks(RunMark.BUDGET)
                    .succeeded()
                    .build());

            assertThat(service.pipeline().collect().problem()).isFalse();
        }

        @Test
        void pipeline_lastRunFailed_needsAttentionWithError() {
            Run run = runs.insert(RunFixture.collect()
                    .startedAt(NOW)
                    .failedAt(NOW, "jobs.ch answered 503")
                    .build());

            assertThat(service.pipeline().attention())
                    .containsExactly(new RunFailed(run.id(), RunStage.COLLECT, "jobsch", "jobs.ch answered 503", NOW));
        }

        @Test
        void pipeline_blockedThenOk_isNoProblem() {
            runs.insert(RunFixture.collect()
                    .withLaunchId("launch-0")
                    .startedAt(MONTH_AGO)
                    .withMarks(RunMark.BLOCKED)
                    .succeeded()
                    .build());
            runs.insert(RunFixture.collect().startedAt(NOW).succeeded().build());

            assertThat(service.pipeline().collect().problem()).isFalse();
        }

        @Test
        void pipeline_skippedRunAfterBlock_keepsProblem() {
            runs.insert(RunFixture.collect()
                    .withLaunchId("launch-0")
                    .startedAt(MONTH_AGO)
                    .withMarks(RunMark.BLOCKED)
                    .succeeded()
                    .build());
            runs.insert(RunFixture.collect()
                    .withLaunchId("launch-2")
                    .withTrigger(RunTrigger.SCHEDULE)
                    .startedAt(NOW)
                    .withMarks(RunMark.SKIPPED)
                    .failedAt(NOW, "cooling down")
                    .build());

            assertThat(service.pipeline().collect().problem()).isTrue();
        }

        @Test
        void pipeline_disabledSourceBlocked_isNoProblem() {
            sources.replace(
                    SourceConfigFixture.create().withId("jobsch").disabled().build());
            runs.insert(RunFixture.collect()
                    .startedAt(NOW)
                    .withMarks(RunMark.BLOCKED)
                    .succeeded()
                    .build());

            assertThat(service.pipeline().attention()).isEmpty();
        }
    }

    @Nested
    class Evaluate {

        @Test
        void pipeline_batchOut_isRunningWithoutQueueNotice() {
            store(vacancies, journeys.discovered(WEEK_AGO).fetched());
            store(vacancies, journeys.discovered(WEEK_AGO).fetched());
            evaluation.nextBatch(EvaluationStage.FILTER, 1, null);

            Pipeline pipeline = service.pipeline();

            assertThat(pipeline.evaluate())
                    .extracting(
                            Pipeline.Evaluate::running, Pipeline.Evaluate::leased, Pipeline.Evaluate::waitingForAgent)
                    .containsExactly(true, 1, 2);
            assertThat(pipeline.attention()).isEmpty();
        }

        @Test
        void pipeline_queueWithoutAgent_asksForCollect() {
            store(vacancies, journeys.discovered(WEEK_AGO).fetched());
            store(vacancies, journeys.discovered(WEEK_AGO).passed());

            assertThat(service.pipeline().attention()).containsExactly(new AgentQueue(2));
        }

        @Test
        void pipeline_leaseRanOut_closesRunAndReportsIt() {
            store(vacancies, journeys.discovered(WEEK_AGO).fetched());
            evaluation.nextBatch(EvaluationStage.FILTER, 10, null);
            clock.advance(Duration.ofMinutes(31));

            Pipeline pipeline = service.pipeline();

            assertThat(pipeline.evaluate())
                    .extracting(Pipeline.Evaluate::running, Pipeline.Evaluate::problem)
                    .containsExactly(false, true);
            assertThat(pipeline.attention())
                    .hasSize(2)
                    .first()
                    .isInstanceOfSatisfying(
                            RunFailed.class,
                            failed -> assertThat(failed.stage()).isEqualTo(RunStage.FILTER));
        }

        @Test
        void pipeline_agentSubmitted_showsLastSubmission() {
            Vacancy waiting = store(vacancies, journeys.discovered(WEEK_AGO).fetched());
            String batch = evaluation
                    .nextBatch(EvaluationStage.FILTER, 10, null)
                    .orElseThrow()
                    .id();
            clock.advance(Duration.ofMinutes(3));
            evaluation.submitFilter(
                    batch,
                    List.of(new FilterSubmission(
                            waiting.id(), waiting.role(), new FilterVerdict(Verdict.PASS, List.of(), List.of()))));

            assertThat(service.pipeline().evaluate().lastSubmittedAt()).isEqualTo(NOW.plus(Duration.ofMinutes(3)));
        }

        @Test
        void pipeline_openAiKeyAloneAndNothingSaved_asksForAModel() {
            store(vacancies, journeys.discovered(WEEK_AGO).fetched());
            modelKeys.save(
                    ModelKeyFixture.create().withProvider(ProviderKind.OPENAI).build());

            assertThat(service.pipeline().evaluate().builtIn().blockedBy())
                    .isEqualTo(BuiltInStatus.Blocker.TASK_WITHOUT_MODEL);
        }

        @Test
        void pipeline_builtInRunGoes_isRunningWithItsRunAndNoQueueNotice() {
            store(vacancies, journeys.discovered(WEEK_AGO).fetched());
            modelKeys.save(ModelKeyFixture.create().build());
            modelSettings.save(
                    AiSettingsFixture.create().withLimits(100, "2.00").build());
            String runId = builtIn.start();

            Pipeline pipeline = service.pipeline();

            assertThat(pipeline.evaluate().running()).isTrue();
            assertThat(pipeline.evaluate().builtIn())
                    .isEqualTo(new BuiltInStatus(
                            BuiltInStatus.State.RUNNING,
                            runId,
                            NOW,
                            0,
                            new BigDecimal("0.00"),
                            new BigDecimal("2.00"),
                            0,
                            null,
                            null,
                            null,
                            null));
            assertThat(pipeline.attention()).isEmpty();
        }

        @Test
        void pipeline_builtInIdle_readsActivityOnce() {
            store(vacancies, journeys.discovered(WEEK_AGO).fetched());
            modelKeys.save(ModelKeyFixture.create().build());

            service.pipeline();

            verify(evaluation).activity();
        }

        @Test
        void pipeline_builtInRunEnded_givesItAsLastEnded() {
            Run ended = runs.insert(RunFixture.builtIn()
                    .startedAt(WEEK_AGO)
                    .withUsage(ModelTableFixture.HAIKU, "0.38")
                    .endedAt(WEEK_AGO.plusSeconds(90), StopReason.DONE, null)
                    .build());

            assertThat(service.pipeline().evaluate().builtIn().lastEnded())
                    .isEqualTo(new EndedBuiltInRun(
                            ended.id(), WEEK_AGO.plusSeconds(90), 0, new BigDecimal("0.38"), StopReason.DONE));
        }

        @Test
        void pipeline_builtInRunGoesAfterAnother_givesNoLastEnded() {
            runs.insert(RunFixture.builtIn()
                    .startedAt(WEEK_AGO)
                    .endedAt(WEEK_AGO.plusSeconds(90), StopReason.DONE, null)
                    .build());
            store(vacancies, journeys.discovered(WEEK_AGO).fetched());
            modelKeys.save(ModelKeyFixture.create().build());
            builtIn.start();

            assertThat(service.pipeline().evaluate().builtIn().lastEnded()).isNull();
        }

        @Test
        void pipeline_manualModelWithoutPrice_namesIt() {
            store(vacancies, journeys.discovered(WEEK_AGO).fetched());
            modelKeys.save(ModelKeyFixture.create().build());
            modelSettings.save(AiSettingsFixture.create()
                    .withModels(ModelTableFixture.HAIKU, "claude-new-6")
                    .build());

            BuiltInStatus status = service.pipeline().evaluate().builtIn();

            assertThat(status.blockedBy()).isEqualTo(BuiltInStatus.Blocker.PRICE_UNKNOWN);
            assertThat(status.unpricedModel()).isEqualTo("claude-new-6");
        }

        @Test
        void pipeline_builtInKeyAndWork_canStart() {
            store(vacancies, journeys.discovered(WEEK_AGO).fetched());
            modelKeys.save(ModelKeyFixture.create().build());

            assertThat(service.pipeline().evaluate().builtIn().canStart()).isTrue();
        }

        @Test
        void pipeline_builtInRunFailed_isProblemWithItsReason() {
            Run failed = runs.insert(RunFixture.builtIn()
                    .startedAt(WEEK_AGO)
                    .endedAt(WEEK_AGO.plusSeconds(5), StopReason.MODEL_UNAVAILABLE, "No model")
                    .withFailedTask(NO_RATING_MODEL)
                    .build());

            Pipeline pipeline = service.pipeline();

            assertThat(pipeline.evaluate().problem()).isTrue();
            assertThat(pipeline.attention())
                    .contains(new EvaluationFailed(
                            failed.id(),
                            StopReason.MODEL_UNAVAILABLE,
                            "No model",
                            WEEK_AGO.plusSeconds(5),
                            NO_RATING_MODEL));
        }

        @Test
        void pipeline_stepOfFailedBuiltInRun_isNotAFailureOfItsOwn() {
            runs.insert(RunFixture.evaluation(RunStage.FILTER)
                    .withBuiltInRunId("built-in-1")
                    .startedAt(WEEK_AGO)
                    .failedAt(WEEK_AGO.plusSeconds(5), "The built-in evaluation run built-in-1 failed")
                    .build());

            assertThat(service.pipeline().attention()).isEmpty();
        }

        @Test
        void pipeline_builtInRunFailedThenAnotherEnded_hasNoFailure() {
            runs.insert(RunFixture.builtIn()
                    .startedAt(MONTH_AGO)
                    .endedAt(MONTH_AGO.plusSeconds(5), StopReason.KEY_REJECTED, "401")
                    .build());
            runs.insert(RunFixture.builtIn()
                    .startedAt(WEEK_AGO)
                    .endedAt(WEEK_AGO.plusSeconds(5), StopReason.DONE, null)
                    .build());

            assertThat(service.pipeline().evaluate().problem()).isFalse();
        }
    }

    @Nested
    class AllTimeFunnel {

        @Test
        void pipeline_everyStatus_placesEachVacancyInOneBranchOrTheLastStep() {
            oneInEveryStatusAndEveryDroppedKind();

            Funnel funnel = service.pipeline().funnel();

            assertThat(funnel.steps())
                    .extracting(Funnel.Step::key, Funnel.Step::count, step -> nonZero(step.branches()))
                    .containsExactly(
                            tuple(
                                    StepKey.FOUND,
                                    19,
                                    Map.of(
                                            BranchKey.PENDING,
                                            1,
                                            BranchKey.TITLE_REJECTED,
                                            1,
                                            BranchKey.COMPANY_BLOCKED,
                                            1,
                                            BranchKey.MERGED,
                                            1)),
                            tuple(StepKey.LOADED, 15, Map.of(BranchKey.FILTERED, 3, BranchKey.TO_EVALUATE, 2)),
                            tuple(
                                    StepKey.RATED,
                                    10,
                                    Map.of(
                                            BranchKey.NEW,
                                            2,
                                            BranchKey.WATCHED,
                                            1,
                                            BranchKey.REJECTED,
                                            1,
                                            BranchKey.CLOSED,
                                            1)),
                            tuple(StepKey.SHORTLISTED, 5, Map.of(BranchKey.TO_APPLY, 3, BranchKey.CLOSED, 1)),
                            tuple(StepKey.APPLIED, 1, Map.of()));
        }

        @Test
        void pipeline_rejectedAfterShortlisting_stopsAtShortlisted() {
            store(vacancies, journeys.discovered(WEEK_AGO).shortlisted().rejected("consulting"));

            assertThat(service.pipeline().funnel().steps())
                    .filteredOn(step -> step.key() == StepKey.SHORTLISTED)
                    .singleElement()
                    .extracting(step -> nonZero(step.branches()))
                    .isEqualTo(Map.of(BranchKey.REJECTED, 1));
        }

        @Test
        void pipeline_filteredByCard_stopsAtFound() {
            store(vacancies, VacancyFixture.create().filteredByCard("role", "Software Engineer", 1));
            store(vacancies, journeys.discovered(WEEK_AGO).filtered("language"));

            assertThat(service.pipeline().funnel().steps())
                    .extracting(Funnel.Step::key, Funnel.Step::count, step -> nonZero(step.branches()))
                    .startsWith(
                            tuple(StepKey.FOUND, 2, Map.of(BranchKey.CARD_FILTERED, 1)),
                            tuple(StepKey.LOADED, 1, Map.of(BranchKey.FILTERED, 1)));
        }

        @Test
        void pipeline_filteredByTextCardAndBlockedCompany_countsAllInEvaluateAndApartInTheFunnel() {
            store(vacancies, VacancyFixture.create().filteredByCard("language", "German C1", 1));
            store(vacancies, journeys.discovered(WEEK_AGO).filtered("language"));
            store(vacancies, journeys.discovered(WEEK_AGO).companyBlocked());

            Pipeline pipeline = service.pipeline();

            assertThat(pipeline.evaluate())
                    .extracting(Pipeline.Evaluate::filtered, Pipeline.Evaluate::filteredByCriterion)
                    .containsExactly(3, Map.of("language", 2));
            assertThat(pipeline.collect().companyBlocked()).isOne();
            assertThat(pipeline.funnel().steps())
                    .extracting(Funnel.Step::key, step -> nonZero(step.branches()))
                    .startsWith(
                            tuple(StepKey.FOUND, Map.of(BranchKey.CARD_FILTERED, 1, BranchKey.COMPANY_BLOCKED, 1)),
                            tuple(StepKey.LOADED, Map.of(BranchKey.FILTERED, 1)));
        }

        @Test
        void pipeline_closedBeforeItsTextCame_stopsAtFound() {
            store(vacancies, journeys.discovered(WEEK_AGO).closed());

            assertThat(service.pipeline().funnel().steps())
                    .extracting(Funnel.Step::key, Funnel.Step::count)
                    .containsExactly(
                            tuple(StepKey.FOUND, 1),
                            tuple(StepKey.LOADED, 0),
                            tuple(StepKey.RATED, 0),
                            tuple(StepKey.SHORTLISTED, 0),
                            tuple(StepKey.APPLIED, 0));
        }

        @Test
        void pipeline_closedUnseen_countsApartFromThoseTheEmployerClosed() {
            store(vacancies, journeys.discovered(WEEK_AGO).closedUnseen());
            store(vacancies, journeys.discovered(WEEK_AGO).closed());

            assertThat(service.pipeline().funnel().steps())
                    .filteredOn(step -> step.key() == StepKey.FOUND)
                    .singleElement()
                    .extracting(step -> nonZero(step.branches()))
                    .isEqualTo(Map.of(BranchKey.UNSEEN, 1, BranchKey.CLOSED, 1));
        }

        @Test
        void pipeline_noVacancy_givesEveryStepAndBranchWithZero() {
            assertThat(service.pipeline().funnel().steps())
                    .allSatisfy(step -> assertThat(step.count()).isZero())
                    .flatExtracting(Funnel.Step::branches)
                    .extracting(Funnel.Branch::count)
                    .containsOnly(0);
        }

        private static Map<BranchKey, Integer> nonZero(List<Funnel.Branch> branches) {
            return branches.stream()
                    .filter(branch -> branch.count() > 0)
                    .collect(Collectors.toMap(Funnel.Branch::key, Funnel.Branch::count));
        }
    }

    @Nested
    class Attention {

        @Test
        void pipeline_possibleDuplicates_needAttention() {
            Vacancy original = store(
                    vacancies,
                    VacancyFixture.create().withIdAndSource("vacancy-1").fetched());
            store(
                    vacancies,
                    linkedTo(original, "vacancy-2", DuplicateLink.Kind.DOUBTFUL).fetched());

            assertThat(service.pipeline().attention()).contains(new DuplicatesWaiting(1));
        }

        @Test
        void pipeline_closedWhilePreparedThisWeek_needsAttention() {
            Vacancy closed = store(
                    vacancies,
                    journeys.discovered(NOW.minus(Duration.ofDays(2)))
                            .prepared()
                            .closed());

            assertThat(service.pipeline().attention())
                    .containsExactly(new ClosedInPreparation(
                            closed.id(),
                            "company-1",
                            "Example AG",
                            "Senior Software Engineer",
                            closed.history().getLast().at()));
        }

        @Test
        void pipeline_shortlistedWithoutCv_needsCv() {
            store(vacancies, journeys.discovered(WEEK_AGO).shortlisted());
            store(vacancies, journeys.discovered(WEEK_AGO).prepared());

            assertThat(service.pipeline().attention()).containsExactly(new CvMissing(2));
        }

        @Test
        void pipeline_shortlistedWithCv_needsNoCv() {
            cvs.save(CvFixture.create().build());
            store(vacancies, journeys.discovered(WEEK_AGO).shortlisted());

            assertThat(service.pipeline().attention()).isEmpty();
        }

        @Test
        void pipeline_closedWhileShortlistedLongAgo_isOnlyCounted() {
            store(vacancies, journeys.discovered(MONTH_AGO).shortlisted().closed());

            Pipeline pipeline = service.pipeline();

            assertThat(pipeline.attention()).isEmpty();
            assertThat(pipeline.prepare().closed()).isEqualTo(1);
        }

        @Test
        void pipeline_closedWhileNew_isNoAttention() {
            store(
                    vacancies,
                    journeys.discovered(NOW.minus(Duration.ofDays(1)))
                            .rated(Band.GREEN)
                            .closed());

            assertThat(service.pipeline().attention()).isEmpty();
        }

        @Test
        void pipeline_watchedCompany_isNoAttention() {
            companies.insert(CompanyFixture.create()
                    .unsaved()
                    .withName("Glarus Data AG")
                    .withWatch()
                    .build());

            assertThat(service.pipeline().attention()).isEmpty();
        }

        @Test
        void pipeline_spellingsTheAgentCouldNotMark_needAttentionWithoutThoseWaitingForTheAgent() {
            places.insertAlias(PlaceAliasFixture.create()
                    .unsaved()
                    .withRaw("Buchs")
                    .ambiguous()
                    .build());
            places.insertAlias(PlaceAliasFixture.create()
                    .unsaved()
                    .withRaw("Nowhere")
                    .unsure()
                    .build());
            places.insertAlias(
                    PlaceAliasFixture.create().unsaved().withRaw("Cham").build());
            places.insertAlias(PlaceAliasFixture.create()
                    .unsaved()
                    .withRaw("Remote")
                    .remote()
                    .build());
            places.insertAlias(PlaceAliasFixture.create()
                    .unsaved()
                    .withRaw("Opportunity")
                    .noPlace()
                    .build());
            places.insertAlias(PlaceAliasFixture.create()
                    .unsaved()
                    .withRaw("Bern")
                    .waitingByUser()
                    .build());

            assertThat(service.pipeline().attention()).containsExactly(new PlacesWaiting(3, 0));
        }

        @Test
        void pipeline_placeLikeAnotherOne_needsAttention() {
            Place country = places.insert(PlaceFixture.country().unsaved().build());
            Place cham = places.insert(PlaceFixture.city()
                    .unsaved()
                    .withName("Cham")
                    .withParentId(country.id())
                    .build());
            places.insert(PlaceFixture.city()
                    .unsaved()
                    .withName("Chamm")
                    .withParentId(country.id())
                    .withPossibleDuplicateOf(cham.id())
                    .build());

            assertThat(service.pipeline().attention()).containsExactly(new PlacesWaiting(0, 1));
        }

        @Test
        void pipeline_proposalsWaitingAmongAnswered_needAttentionWithTheirCount() {
            proposals.insert(RuleProposalFixture.create().build());
            proposals.insert(RuleProposalFixture.create()
                    .withChange(RuleProposalFixture.DROP_ENTWICKLER)
                    .accepted(NOW, 4)
                    .build());

            assertThat(service.pipeline().attention()).containsExactly(new ProposalsWaiting(1));
        }

        @Test
        void pipeline_placeLikeOneNoLongerStored_isNoAttention() {
            Place country = places.insert(PlaceFixture.country().unsaved().build());
            places.insert(PlaceFixture.city()
                    .unsaved()
                    .withName("Chamm")
                    .withParentId(country.id())
                    .withPossibleDuplicateOf("place-gone")
                    .build());

            assertThat(service.pipeline().attention()).isEmpty();
        }
    }
}
