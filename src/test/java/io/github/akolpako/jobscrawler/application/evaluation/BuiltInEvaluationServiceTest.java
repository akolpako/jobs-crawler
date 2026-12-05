package io.github.akolpako.jobscrawler.application.evaluation;

import static io.github.akolpako.jobscrawler.application.fake.StoredVacancies.store;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.company.CompanyFacts;
import io.github.akolpako.jobscrawler.application.fake.FakeApplicationRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeCompanyRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeCriteriaRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeEvaluateLock;
import io.github.akolpako.jobscrawler.application.fake.FakeModelCatalog;
import io.github.akolpako.jobscrawler.application.fake.FakeModelKeyRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeModelSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeModelTables;
import io.github.akolpako.jobscrawler.application.fake.FakePlaceRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeRunRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSourceConfigRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeTownRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeVacancyRepository;
import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.application.fake.QueuedExecutor;
import io.github.akolpako.jobscrawler.application.model.ModelKeyService;
import io.github.akolpako.jobscrawler.application.model.ModelSettingsService;
import io.github.akolpako.jobscrawler.application.model.UnknownModelsLine;
import io.github.akolpako.jobscrawler.application.place.PlaceStores;
import io.github.akolpako.jobscrawler.application.place.SpellingQueue;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationRunningException;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import io.github.akolpako.jobscrawler.domain.assertion.RunAssert;
import io.github.akolpako.jobscrawler.domain.fixture.Journey;
import io.github.akolpako.jobscrawler.domain.fixture.Journeys;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelSettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture;
import io.github.akolpako.jobscrawler.domain.fixture.OfferedModelFixture;
import io.github.akolpako.jobscrawler.domain.fixture.RunFixture;
import io.github.akolpako.jobscrawler.domain.model.ModelChoice;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.OfferedModel;
import io.github.akolpako.jobscrawler.domain.model.PreferenceTables;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.run.ChosenModels;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunMark;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import io.github.akolpako.jobscrawler.domain.run.RunTrigger;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class BuiltInEvaluationServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-05T10:00:00Z");
    private static final OfferedModel HAIKU = OfferedModelFixture.of(
                    ModelTableFixture.HAIKU, "Claude Haiku 5.5", "haiku")
            .build();
    private static final OfferedModel SONNET = OfferedModelFixture.of(
                    ModelTableFixture.SONNET, "Claude Sonnet 5.5", "sonnet")
            .build();
    private static final OfferedModel OPUS = OfferedModelFixture.of(ModelTableFixture.OPUS, "Claude Opus 5.5", "opus")
            .build();
    private static final OfferedModel UNKNOWN_SONNET = OfferedModelFixture.of(
                    "claude-sonnet-5-7", "Claude Sonnet 5.7", "sonnet")
            .build();

    private final Journeys journeys = new Journeys();
    private final MutableClock clock = new MutableClock(NOW);
    private final FakeVacancyRepository vacancies = new FakeVacancyRepository();
    private final FakeRunRepository runs = new FakeRunRepository();
    private final FakeCriteriaRepository criteria = new FakeCriteriaRepository();
    private final FakePlaceRepository places = new FakePlaceRepository();
    private final FakeModelKeyRepository keys = new FakeModelKeyRepository();
    private final FakeModelSettingsRepository settings = new FakeModelSettingsRepository();
    private final FakeModelTables tables =
            new FakeModelTables(ModelTableFixture.create().build());
    private final FakeModelCatalog catalog = new FakeModelCatalog();
    private final FakeEvaluateLock lock = new FakeEvaluateLock();
    private final QueuedExecutor executor = new QueuedExecutor();
    private final BuiltInJournal journal = new BuiltInJournal(runs, clock);
    private final BuiltInEvaluationService service = service(executor, vacancies);

    private BuiltInEvaluationService service(Executor runsOn, FakeVacancyRepository vacanciesOf) {
        SpellingQueue spellings = new SpellingQueue(
                new PlaceStores(places, vacanciesOf, new FakeSourceConfigRepository()),
                new FakeTownRepository().downloads(places, clock),
                clock);
        EvaluationService evaluation = new EvaluationService(
                new EvaluationStores(vacanciesOf, criteria, runs),
                new CompanyFacts(
                        new FakeCompanyRepository(),
                        new FakeApplicationRepository(),
                        new PipelineClock(new FakeSettingsRepository(), clock)),
                spellings,
                clock);
        ModelKeyService keyModels = new ModelKeyService(
                keys,
                new ModelSettingsService(settings, new PreferenceTables(Set.of(ProviderKind.ANTHROPIC))),
                catalog,
                new UnknownModelsLine(tables),
                clock);
        return new BuiltInEvaluationService(
                new ModelAccess(settings, keys, tables, keyModels),
                new WaitingWork(evaluation, spellings),
                lock,
                journal,
                runsOn);
    }

    @BeforeEach
    void keyCriteriaAndWork() {
        criteria.insert(Journey.CRITERIA);
        keys.save(ModelKeyFixture.create().build());
        store(vacancies, journeys.discovered(NOW).fetched());
        catalog.offers(List.of(HAIKU, SONNET, OPUS));
    }

    private Run startedAndRun() {
        String runId = service.start();
        executor.runAll();
        return runs.get(runId);
    }

    private static final class RejectingExecutor implements Executor {

        @Override
        public void execute(Runnable task) {
            throw new RejectedExecutionException("shut down");
        }
    }

    @Nested
    class Start {

        @Test
        void start_defaultTier_recordsChosenPairAndEndsDone() {
            Run run = startedAndRun();

            RunAssert.assertThat(run)
                    .hasStage(RunStage.EVALUATE)
                    .isOk()
                    .hasStopReason(StopReason.DONE)
                    .hasChoice(new ModelChoice.Auto(ModelTier.BALANCED))
                    .hasModelsChosen(new ChosenModels(ModelTableFixture.HAIKU, ModelTableFixture.SONNET, false, false));
            assertThat(run.trigger()).isEqualTo(RunTrigger.MANUAL);
        }

        @Test
        void start_firstModelOfTierMissing_takesFallback() {
            catalog.offers(List.of(HAIKU, OPUS));

            RunAssert.assertThat(startedAndRun())
                    .hasModelsChosen(new ChosenModels(ModelTableFixture.HAIKU, ModelTableFixture.OPUS, false, true));
        }

        @Test
        void start_beforeBackground_runGoesWithoutModels() {
            String runId = service.start();

            RunAssert.assertThat(runs.get(runId)).isGoing(false).hasModelsChosen(null);
        }

        @Test
        void start_manualModelsOffered_recordsThemAndManualChoice() {
            settings.save(ModelSettingsFixture.create()
                    .withModels(ModelTableFixture.SONNET, ModelTableFixture.OPUS)
                    .build());

            RunAssert.assertThat(startedAndRun())
                    .hasStopReason(StopReason.DONE)
                    .hasChoice(new ModelChoice.Manual(ModelTableFixture.SONNET, ModelTableFixture.OPUS))
                    .hasModelsChosen(new ChosenModels(ModelTableFixture.SONNET, ModelTableFixture.OPUS, false, false));
        }

        @Test
        void start_refreshesModelsOfKey() {
            startedAndRun();

            assertThat(keys.find(ProviderKind.ANTHROPIC).orElseThrow().offered().models())
                    .containsExactly(HAIKU, SONNET, OPUS);
        }

        @Test
        void start_ended_releasesLock() {
            startedAndRun();

            assertThat(lock.held()).isFalse();
        }

        @Test
        void start_staleRunLeftGoing_endsItInterrupted() {
            Run stale = runs.insert(
                    RunFixture.builtIn().startedAt(NOW.minusSeconds(600)).build());

            service.start();

            RunAssert.assertThat(runs.get(stale.id()))
                    .hasFailedWith("The server stopped while the run was going")
                    .hasStopReason(StopReason.INTERRUPTED);
        }

        @Test
        void start_executorRefuses_endsFaultAndReleasesLock() {
            String runId = service(new RejectingExecutor(), vacancies).start();

            RunAssert.assertThat(runs.get(runId)).hasStatus(RunStatus.FAILED).hasStopReason(StopReason.FAULT);
            assertThat(lock.held()).isFalse();
        }
    }

    @Nested
    class ModelUnavailable {

        @Test
        void start_noModelOfTierOffered_endsWithoutModels() {
            catalog.offers(List.of(UNKNOWN_SONNET));

            RunAssert.assertThat(startedAndRun())
                    .hasFailedWith("No model of the tier balanced is available to the key of Anthropic")
                    .hasStopReason(StopReason.MODEL_UNAVAILABLE)
                    .hasModelsChosen(null);
        }

        @Test
        void start_manualModelNotOffered_endsWithoutModels() {
            settings.save(ModelSettingsFixture.create()
                    .withModels(ModelTableFixture.HAIKU, ModelTableFixture.OPUS)
                    .build());
            catalog.offers(List.of(HAIKU, SONNET));

            RunAssert.assertThat(startedAndRun())
                    .hasFailedWith("Model claude-opus-5-5 is not available to the key of Anthropic")
                    .hasStopReason(StopReason.MODEL_UNAVAILABLE)
                    .hasModelsChosen(null);
        }

        @Test
        void start_providerRefusesKey_endsKeyRejected() {
            catalog.failsWith(ProviderFailure.KEY_REJECTED);

            RunAssert.assertThat(startedAndRun())
                    .hasFailedWith("Anthropic answered with KEY_REJECTED")
                    .hasStopReason(StopReason.KEY_REJECTED);
        }

        @Test
        void start_providerOutOfReach_endsUnavailableAndReleasesLock() {
            catalog.failsWith(ProviderFailure.UNAVAILABLE);

            RunAssert.assertThat(startedAndRun()).hasStopReason(StopReason.UNAVAILABLE);
            assertThat(lock.held()).isFalse();
        }
    }

    @Nested
    class Refused {

        @Test
        void start_noKey_isRefusedWithoutRun() {
            keys.delete(ProviderKind.ANTHROPIC);

            assertThatThrownBy(service::start)
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("Anthropic has no key: save one first");
            assertThat(runs.findByStatus(RunStatus.RUNNING)).isEmpty();
        }

        @Test
        void start_manualModelWithoutPriceAndLimitByMoney_isRefused() {
            settings.save(ModelSettingsFixture.create()
                    .withModels(ModelTableFixture.HAIKU, "claude-sonnet-5-7")
                    .build());

            assertThatThrownBy(service::start)
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("The server knows no price of model claude-sonnet-5-7: set the limit by money to 0 "
                            + "or choose another model");
        }

        @Test
        void start_manualModelWithoutPriceAndNoLimitByMoney_starts() {
            settings.save(ModelSettingsFixture.create()
                    .withModels(ModelTableFixture.HAIKU, "claude-sonnet-5-7")
                    .withLimits(10, "0")
                    .build());

            assertThat(service.start()).isNotBlank();
        }

        @Test
        void start_nothingWaits_isRefused() {
            BuiltInEvaluationService nothingWaits = service(executor, new FakeVacancyRepository());

            assertThatThrownBy(nothingWaits::start)
                    .isInstanceOf(IllegalTransitionException.class)
                    .hasMessage("Nothing waits for the evaluation: no vacancy to filter or rate and no place to "
                            + "recognise");
        }

        @Test
        void start_runGoes_isRefusedWithItsId() {
            String first = service.start();

            assertThatThrownBy(service::start)
                    .isInstanceOfSatisfying(
                            EvaluationRunningException.class,
                            e -> assertThat(e.runIds()).containsExactly(first));
        }

        @Test
        void start_lockHeldElsewhere_isRefusedWithoutRun() {
            lock.tryAcquire();

            assertThatThrownBy(service::start)
                    .isInstanceOfSatisfying(
                            EvaluationRunningException.class,
                            e -> assertThat(e.runIds()).isEmpty());
            assertThat(runs.findByStatus(RunStatus.RUNNING)).isEmpty();
        }
    }

    @Nested
    class Stop {

        @Test
        void stop_runGoes_asksItToStop() {
            String runId = service.start();

            Run stopping = service.stop(runId).orElseThrow();

            RunAssert.assertThat(stopping).isGoing(true);
        }

        @Test
        void stop_beforeModelsChosen_endsRunStoppedOk() {
            String runId = service.start();
            service.stop(runId);

            executor.runAll();

            RunAssert.assertThat(runs.get(runId))
                    .isOk()
                    .hasMarks(RunMark.STOPPED)
                    .hasStopReason(StopReason.STOPPED);
        }

        @Test
        void stop_twice_staysAsked() {
            String runId = service.start();
            service.stop(runId);

            RunAssert.assertThat(service.stop(runId).orElseThrow()).isGoing(true);
        }

        @Test
        void stop_runEnded_isRefused() {
            String runId = startedAndRun().id();

            assertThatThrownBy(() -> service.stop(runId))
                    .isInstanceOf(IllegalTransitionException.class)
                    .hasMessage("Run " + runId + " of the evaluation by the model is not running");
        }

        @Test
        void stop_unknownRun_isEmpty() {
            assertThat(service.stop("r404")).isEmpty();
        }

        @Test
        void stop_runOfOtherStage_isEmpty() {
            Run collect = runs.insert(RunFixture.collect().build());

            assertThat(service.stop(collect.id())).isEmpty();
        }
    }

    @Nested
    class Interrupted {

        @Test
        void failInterruptedRuns_lockFree_endsRunLeftGoing() {
            Run stale = runs.insert(RunFixture.builtIn().build());

            int ended = service.failInterruptedRuns();

            assertThat(ended).isEqualTo(1);
            RunAssert.assertThat(runs.get(stale.id())).hasStopReason(StopReason.INTERRUPTED);
        }

        @Test
        void failInterruptedRuns_runGoesElsewhere_keepsIt() {
            String runId = service.start();

            int ended = service.failInterruptedRuns();

            assertThat(ended).isZero();
            RunAssert.assertThat(runs.get(runId)).isGoing(false);
        }
    }
}
