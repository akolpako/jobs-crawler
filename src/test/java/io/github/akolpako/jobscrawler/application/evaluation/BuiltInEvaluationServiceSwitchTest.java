package io.github.akolpako.jobscrawler.application.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.BuiltInStatus;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.BuiltInStatus.Blocker;
import io.github.akolpako.jobscrawler.domain.assertion.RunAssert;
import io.github.akolpako.jobscrawler.domain.assertion.VacancyAssert;
import io.github.akolpako.jobscrawler.domain.fixture.AiSettingsFixture;
import io.github.akolpako.jobscrawler.domain.model.AiSettings;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.StageWorker;
import io.github.akolpako.jobscrawler.domain.model.TaskChoice;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunMark;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class BuiltInEvaluationServiceSwitchTest extends BuiltInHarness {

    private static final String UNPRICED = "claude-sonnet-5-7";

    private static AiSettingsFixture evaluatedByAgent() {
        return AiSettingsFixture.create().withWorkers(StageWorker.AGENT, StageWorker.API);
    }

    @Nested
    class ByAgent {

        @Test
        void start_agentEvaluates_isRefusedWithoutRun() {
            settings.save(evaluatedByAgent().build());

            assertThatThrownBy(service::start)
                    .isInstanceOf(IllegalTransitionException.class)
                    .hasMessageContaining("/jobs");
            assertThat(runs.findByStatus(RunStatus.RUNNING)).isEmpty();
            assertThat(lock.held()).isFalse();
        }

        @Test
        void status_agentEvaluatesAndEverythingElseIsMissing_namesTheAgent() {
            keys.delete(ProviderKind.ANTHROPIC);
            settings.save(evaluatedByAgent()
                    .with(AiTask.RATING, new TaskChoice.Unset())
                    .withModel(AiTask.HARD_RULES, UNPRICED, null)
                    .build());

            BuiltInStatus status = service.status();

            assertThat(status.blockedBy()).isEqualTo(Blocker.BY_AGENT);
            assertThat(status.taskWithoutModel()).isNull();
        }

        @Test
        void start_agentPreparesApplications_starts() {
            settings.save(AiSettingsFixture.create()
                    .withWorkers(StageWorker.API, StageWorker.AGENT)
                    .build());

            assertThat(service.start()).isNotBlank();
        }

        @Test
        void run_switchChangesWhileItGoes_goesOnToItsEnd() {
            String runId = startedThenGivenToTheAgent();

            executor.runAll();

            RunAssert.assertThat(runs.get(runId)).isOk().hasStopReason(StopReason.DONE);
            VacancyAssert.assertThat(vacancies.get(first)).hasStatus(VacancyStatus.NEW);
        }

        @Test
        void stop_switchChangedWhileTheRunGoes_stopsIt() {
            String runId = startedThenGivenToTheAgent();

            service.stop(runId);
            executor.runAll();

            RunAssert.assertThat(runs.get(runId))
                    .isOk()
                    .hasMarks(RunMark.STOPPED)
                    .hasStopReason(StopReason.STOPPED);
        }

        private String startedThenGivenToTheAgent() {
            long version = Objects.requireNonNull(
                    settings.save(AiSettingsFixture.create().build()).version());
            String runId = service.start();
            settings.save(evaluatedByAgent().withVersion(version).build());
            return runId;
        }
    }

    @Nested
    class WithoutModel {

        @ParameterizedTest
        @EnumSource(names = {"HARD_RULES", "RATING"})
        void start_requiredTaskWithoutChoice_isRefusedWithoutACall(AiTask task) {
            settings.save(AiSettingsFixture.create()
                    .with(task, new TaskChoice.Unset())
                    .build());

            assertThatThrownBy(service::start)
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessageContaining("no model");
            assertThat(catalog.asked()).isEmpty();
            assertThat(model.calls()).isEmpty();
        }

        @ParameterizedTest
        @EnumSource(names = {"HARD_RULES", "RATING"})
        void status_requiredTaskWithoutChoice_namesTheTask(AiTask task) {
            settings.save(AiSettingsFixture.create()
                    .with(task, new TaskChoice.Unset())
                    .build());

            BuiltInStatus status = service.status();

            assertThat(status.blockedBy()).isEqualTo(Blocker.TASK_WITHOUT_MODEL);
            assertThat(status.taskWithoutModel()).isEqualTo(task);
        }

        @Test
        void status_nothingChosen_namesTheHardRules() {
            settings.save(AiSettings.EMPTY);

            assertThat(service.status().taskWithoutModel()).isEqualTo(AiTask.HARD_RULES);
        }
    }

    @Nested
    class ListOfModels {

        @Test
        void run_everyTaskOnOneProvider_asksForTheListOnce() {
            startedAndRun();

            assertThat(catalog.asked()).hasSize(1);
        }

        @ParameterizedTest
        @EnumSource(names = {"HARD_RULES", "RATING", "REJECTION_CHECK"})
        void run_modelOfATaskThatEndsTheRunIsGone_failsBeforeAnyCall(AiTask task) {
            settings.save(AiSettingsFixture.create()
                    .withModel(task, UNPRICED, null)
                    .withLimits(50, "0")
                    .build());

            RunAssert.assertThat(startedAndRun())
                    .hasStatus(RunStatus.FAILED)
                    .hasStopReason(StopReason.MODEL_UNAVAILABLE);
            assertThat(model.calls()).isEmpty();
            assertThat(model.ratingCalls()).isEmpty();
        }

        @ParameterizedTest
        @EnumSource(names = {"COMPANY_BRIEFS", "TRANSLATION"})
        void run_modelOfAnOptionalTaskIsGone_leavesTheTaskOut(AiTask task) {
            settings.save(AiSettingsFixture.create()
                    .withBriefs(false)
                    .withTranslate(false)
                    .withModel(task, UNPRICED, null)
                    .withLimits(50, "0")
                    .build());

            Run run = startedAndRun();

            RunAssert.assertThat(run).hasStatus(RunStatus.OK).hasStopReason(StopReason.DONE);
            assertThat(run.errors())
                    .singleElement()
                    .asString()
                    .contains("is off for the rest of the run", UNPRICED, "is not available to the key");
            VacancyAssert.assertThat(vacancies.get(first)).hasStatus(VacancyStatus.NEW);
            assertThat(List.of(model.briefCalls(), model.translationCalls()))
                    .allSatisfy(calls -> assertThat(calls).isEmpty());
        }
    }
}
