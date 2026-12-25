package io.github.akolpako.jobscrawler.application.evaluation;

import static io.github.akolpako.jobscrawler.application.fake.StoredVacancies.store;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.fake.FakeVacancyRepository;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EndedBuiltInRun;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationRunningException;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.assertion.RunAssert;
import io.github.akolpako.jobscrawler.domain.fixture.AiSettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture;
import io.github.akolpako.jobscrawler.domain.fixture.RunFixture;
import io.github.akolpako.jobscrawler.domain.fixture.RunTasksFixture;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.TaskProblem;
import io.github.akolpako.jobscrawler.domain.run.BuiltInCounters;
import io.github.akolpako.jobscrawler.domain.run.BuiltInEvaluation;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunMark;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import io.github.akolpako.jobscrawler.domain.run.RunTrigger;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class BuiltInEvaluationServiceTest extends BuiltInHarness {

    @Nested
    class Start {

        @Test
        void start_defaultTier_recordsModelOfEveryTaskAndEndsDone() {
            Run run = startedAndRun();

            RunAssert.assertThat(run)
                    .hasStage(RunStage.EVALUATE)
                    .isOk()
                    .hasStopReason(StopReason.DONE)
                    .hasTier(ModelTier.BALANCED)
                    .hasTasks(RunTasksFixture.create()
                            .with(AiTask.COMPANY_BRIEFS, ModelTableFixture.SONNET)
                            .with(AiTask.TRANSLATION, ModelTableFixture.HAIKU)
                            .build());
            assertThat(run.trigger()).isEqualTo(RunTrigger.MANUAL);
        }

        @Test
        void start_firstModelOfTierMissing_takesFallback() {
            catalog.offers(List.of(HAIKU, OPUS));

            RunAssert.assertThat(startedAndRun())
                    .hasTasks(RunTasksFixture.create()
                            .with(AiTask.RATING, ModelTableFixture.OPUS, ModelTableFixture.SONNET)
                            .with(AiTask.COMPANY_BRIEFS, ModelTableFixture.OPUS, ModelTableFixture.SONNET)
                            .with(AiTask.TRANSLATION, ModelTableFixture.HAIKU)
                            .build());
        }

        @Test
        void start_briefsAndTranslationOff_recordsOnlyTheTasksOfTheTwoSteps() {
            settings.save(AiSettingsFixture.create()
                    .withTier(ModelTier.BALANCED)
                    .withBriefs(false)
                    .withTranslate(false)
                    .build());

            RunAssert.assertThat(startedAndRun())
                    .hasTasks(RunTasksFixture.create().build());
        }

        @Test
        void start_modelWithoutWebSearch_recordsWhyTheBriefsHadNone() {
            settings.save(AiSettingsFixture.create()
                    .withTier(ModelTier.BALANCED)
                    .withBriefs(true)
                    .withTranslate(false)
                    .build());
            model.withoutWebSearch();

            RunAssert.assertThat(startedAndRun())
                    .hasStopReason(StopReason.DONE)
                    .hasTasks(RunTasksFixture.create()
                            .withProblem(AiTask.COMPANY_BRIEFS, TaskProblem.NO_WEB_SEARCH)
                            .build());
        }

        @Test
        void start_beforeBackground_runGoesWithoutModels() {
            String runId = service.start();

            RunAssert.assertThat(runs.get(runId)).isGoing(false).hasTasks(List.of());
        }

        @Test
        void start_manualModelsOffered_recordsThemAndManualChoice() {
            settings.save(AiSettingsFixture.create()
                    .withModels(ModelTableFixture.SONNET, ModelTableFixture.OPUS)
                    .build());

            RunAssert.assertThat(startedAndRun())
                    .hasStopReason(StopReason.DONE)
                    .hasNoTier()
                    .hasTasks(RunTasksFixture.create()
                            .withFilter(ModelTableFixture.SONNET)
                            .with(AiTask.RATING, ModelTableFixture.OPUS)
                            .with(AiTask.TRANSLATION, ModelTableFixture.SONNET)
                            .build());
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
        void start_noModelOfTierOffered_namesTheFirstTaskWithoutOne() {
            catalog.offers(List.of(UNKNOWN_SONNET));

            RunAssert.assertThat(startedAndRun())
                    .hasFailedWith(
                            "Task hard rules, Anthropic: No model of the tier balanced is available to the key of Anthropic")
                    .hasStopReason(StopReason.MODEL_UNAVAILABLE)
                    .hasFailedTask(AiTask.HARD_RULES, ProviderKind.ANTHROPIC, null);
        }

        @Test
        void start_manualModelNotOffered_recordsTheTasksAndNamesTheModel() {
            settings.save(AiSettingsFixture.create()
                    .withModels(ModelTableFixture.HAIKU, ModelTableFixture.OPUS)
                    .build());
            catalog.offers(List.of(HAIKU, SONNET));

            RunAssert.assertThat(startedAndRun())
                    .hasFailedWith(
                            "Task rating, Anthropic: Model claude-opus-5-5 is not available to the key of Anthropic")
                    .hasStopReason(StopReason.MODEL_UNAVAILABLE)
                    .hasFailedTask(AiTask.RATING, ProviderKind.ANTHROPIC, "Claude Opus 5.5")
                    .hasTasks(RunTasksFixture.create()
                            .withProblem(AiTask.RATING, TaskProblem.MODEL_UNAVAILABLE)
                            .build());
        }

        @Test
        void start_providerRefusesKey_endsKeyRejected() {
            catalog.failsWith(ProviderFailure.KEY_REJECTED);

            RunAssert.assertThat(startedAndRun())
                    .hasFailedWith("Task hard rules, Anthropic: Anthropic answered with KEY_REJECTED")
                    .hasStopReason(StopReason.KEY_REJECTED)
                    .hasFailedTask(AiTask.HARD_RULES, ProviderKind.ANTHROPIC, null);
        }

        @Test
        void start_providerOutOfReach_endsUnavailableAndReleasesLock() {
            catalog.failsWith(ProviderFailure.UNAVAILABLE);

            RunAssert.assertThat(startedAndRun()).hasStopReason(StopReason.UNAVAILABLE);
            assertThat(lock.held()).isFalse();
        }
    }

    @Nested
    class SwitchedOnAfterTheStart {

        @BeforeEach
        void unknownModelOffered() {
            catalog.offers(List.of(HAIKU, SONNET, OPUS, UNKNOWN_SONNET));
        }

        @ParameterizedTest
        @EnumSource(names = {"COMPANY_BRIEFS", "TRANSLATION"})
        void run_modelWithoutPriceAndLimitByMoney_goesOnWithoutTheTask(AiTask task) {
            Run run = switchedOnAfterTheStart(task, "0.75");

            RunAssert.assertThat(run)
                    .hasStopReason(StopReason.DONE)
                    .hasTasks(RunTasksFixture.create()
                            .withProblem(task, TaskProblem.PRICE_UNKNOWN)
                            .build());
            assertThat(run.modelCostUsd()).isNotNull();
        }

        @ParameterizedTest
        @EnumSource(names = {"COMPANY_BRIEFS", "TRANSLATION"})
        void run_modelWithoutPriceAndNoLimitByMoney_takesIt(AiTask task) {
            RunAssert.assertThat(switchedOnAfterTheStart(task, "0"))
                    .hasStopReason(StopReason.DONE)
                    .hasTasks(RunTasksFixture.create()
                            .with(task, "claude-sonnet-5-7")
                            .build());
        }

        private Run switchedOnAfterTheStart(AiTask task, String costUsd) {
            long firstVersion = Objects.requireNonNull(
                    settings.save(bothOff(costUsd).build()).version());
            String runId = service.start();
            settings.save(bothOff(costUsd)
                    .withModel(task, "claude-sonnet-5-7", null)
                    .withVersion(firstVersion)
                    .build());
            executor.runAll();
            return runs.get(runId);
        }

        private AiSettingsFixture bothOff(String costUsd) {
            return AiSettingsFixture.create()
                    .withTier(ModelTier.BALANCED)
                    .withBriefs(false)
                    .withTranslate(false)
                    .withLimits(50, costUsd);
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
            settings.save(AiSettingsFixture.create()
                    .withModels(ModelTableFixture.HAIKU, "claude-sonnet-5-7")
                    .build());

            assertThatThrownBy(service::start)
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("The server knows no price of model claude-sonnet-5-7: leave the money limit empty "
                            + "or choose another model");
        }

        @ParameterizedTest
        @EnumSource(names = {"HARD_RULES", "REJECTION_CHECK", "COMPANY_BRIEFS", "RATING", "TRANSLATION"})
        void start_oneTaskWithoutPriceAndLimitByMoney_isRefused(AiTask task) {
            settings.save(AiSettingsFixture.create()
                    .withModel(task, "claude-sonnet-5-7", null)
                    .build());

            assertThatThrownBy(service::start)
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("The server knows no price of model claude-sonnet-5-7: leave the money limit empty "
                            + "or choose another model");
            assertThat(service.status().unpricedModel()).isEqualTo("claude-sonnet-5-7");
        }

        @ParameterizedTest
        @EnumSource(names = {"CARD_CHECK", "CV_REVIEW", "CV_FIT"})
        void start_taskOfAnotherStageWithoutPrice_starts(AiTask task) {
            settings.save(AiSettingsFixture.create()
                    .withModel(task, "claude-sonnet-5-7", null)
                    .build());

            assertThat(service.start()).isNotBlank();
        }

        @Test
        void start_manualModelWithoutPriceAndNoLimitByMoney_starts() {
            settings.save(AiSettingsFixture.create()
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

    @Nested
    class Evaluated {

        @Test
        void run_fourVacanciesThroughFilterAndRating_countsFour() {
            store(vacancies, journeys.discovered(NOW).fetched());
            store(vacancies, journeys.discovered(NOW).fetched());
            store(vacancies, journeys.discovered(NOW).fetched());

            Run run = startedAndRun();

            RunAssert.assertThat(run).hasStepCounters(new BuiltInCounters(4, 0, 0, 4, 0, 0, 0, 4, 0, 4));
            assertThat(run.builtIn())
                    .get()
                    .extracting(BuiltInEvaluation::counters)
                    .extracting(BuiltInCounters::evaluated)
                    .isEqualTo(4);
            assertThat(service.status().lastEnded())
                    .extracting(EndedBuiltInRun::evaluated)
                    .isEqualTo(4);
        }

        @Test
        void run_ratesVacancyPassedBefore_countsItOnce() {
            store(vacancies, journeys.discovered(NOW).passed());

            Run run = startedAndRun();

            RunAssert.assertThat(run).hasStepCounters(new BuiltInCounters(1, 0, 0, 2, 0, 0, 0, 2, 0, 1));
            assertThat(service.status().lastEnded())
                    .extracting(EndedBuiltInRun::evaluated)
                    .isEqualTo(2);
        }
    }

    @Test
    void run_keyDeletedAfterItsStart_finishesWithTheKeyItTook() {
        String runId = service.start();
        keys.delete(ProviderKind.ANTHROPIC);

        executor.runAll();

        RunAssert.assertThat(runs.get(runId)).isOk();
        assertThat(keys.find(ProviderKind.ANTHROPIC)).isEmpty();
    }
}
