package io.github.akolpako.jobscrawler.application.port.out.run;

import static io.github.akolpako.jobscrawler.domain.fixture.ModelRefFixture.anthropic;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.application.port.out.shared.ResultPage;
import io.github.akolpako.jobscrawler.domain.assertion.RunAssert;
import io.github.akolpako.jobscrawler.domain.assertion.RunsAssert;
import io.github.akolpako.jobscrawler.domain.fixture.NextAttemptFixture;
import io.github.akolpako.jobscrawler.domain.fixture.RunFixture;
import io.github.akolpako.jobscrawler.domain.fixture.RunTasksFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SourceRequestFixture;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.ModelChoice;
import io.github.akolpako.jobscrawler.domain.model.TaskProblem;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import io.github.akolpako.jobscrawler.domain.run.BuiltInCounters;
import io.github.akolpako.jobscrawler.domain.run.CardCheckOutcome;
import io.github.akolpako.jobscrawler.domain.run.NextAttempt;
import io.github.akolpako.jobscrawler.domain.run.NextRun;
import io.github.akolpako.jobscrawler.domain.run.RefusedVacancy;
import io.github.akolpako.jobscrawler.domain.run.RequestOutcome;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunCounters;
import io.github.akolpako.jobscrawler.domain.run.RunMark;
import io.github.akolpako.jobscrawler.domain.run.RunRefusal;
import io.github.akolpako.jobscrawler.domain.run.RunSnapshot;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.RunState;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import io.github.akolpako.jobscrawler.domain.run.RunTrigger;
import io.github.akolpako.jobscrawler.domain.run.SourceRequest;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import io.github.akolpako.jobscrawler.domain.run.WaitReason;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

public abstract class RunRepositoryContract {

    private static final String BUILT_IN_RUN_ID = "built-in-1";
    private static final Instant STARTED_AT = Instant.parse("2026-11-14T08:00:00Z");
    private static final Instant FINISHED_AT = Instant.parse("2026-11-14T08:10:00Z");
    private static final String UNKNOWN_ID = "0123456789abcdef01234567";

    protected abstract RunRepository repository();

    @Test
    void insert_newRun_assignsId() {
        Run stored =
                repository().insert(RunFixture.collect().startedAt(STARTED_AT).build());

        assertThat(stored.id()).isNotBlank();
    }

    @Test
    void update_builtInRunEnded_isFoundWithAllFields() {
        Run run = repository()
                .insert(RunFixture.builtIn()
                        .withChoice(new ModelChoice.Manual("claude-haiku-5-5", "claude-sonnet-5-5"))
                        .withLimits(20, "1.50")
                        .startedAt(STARTED_AT)
                        .build());
        run.chooseModels(RunTasksFixture.create()
                .with(AiTask.RATING, "claude-sonnet-5-5", "claude-opus-5-5")
                .withProblem(AiTask.COMPANY_BRIEFS, TaskProblem.NO_WEB_SEARCH)
                .with(AiTask.TRANSLATION, "claude-haiku-5-5")
                .build());
        run.used(anthropic("claude-haiku-5-5"), new TokenUsage(1000, 100, 20, 30, 0), new BigDecimal("0.12"));
        run.used(anthropic("claude-x"), new TokenUsage(10, 1, 0, 0, 2), null);
        run.counted(new BuiltInCounters(3, 2, 1, 2, 0, 0, 0, 0, 2));
        run.refused(new RefusedVacancy(
                "vacancy-1",
                RunStage.FILTER,
                2,
                "Vacancy vacancy-1: the role does not match",
                "Senior Java Engineer",
                "Example Systems AG"));
        run.requestStop();
        run.end(StopReason.STOPPED, null, FINISHED_AT);

        Run saved = repository().update(run);

        RunAssert.assertThat(repository().findById(saved.id()).orElseThrow()).hasSameStateAs(saved);
    }

    @Test
    void insert_builtInRunGoing_isFoundWithoutModels() {
        Run stored =
                repository().insert(RunFixture.builtIn().startedAt(STARTED_AT).build());

        RunAssert.assertThat(repository().findById(stored.id()).orElseThrow())
                .hasSameStateAs(stored)
                .isGoing(false)
                .hasTasks(List.of());
    }

    @Test
    void findStartedSince_runsOfStage_returnsThoseFromThenLatestFirst() {
        repository()
                .insert(RunFixture.builtIn()
                        .startedAt(STARTED_AT.minusSeconds(1))
                        .succeeded()
                        .build());
        Run atStart = repository()
                .insert(RunFixture.builtIn().startedAt(STARTED_AT).succeeded().build());
        Run later =
                repository().insert(RunFixture.builtIn().startedAt(FINISHED_AT).build());
        repository().insert(RunFixture.collect().startedAt(FINISHED_AT).build());

        assertThat(repository().findStartedSince(RunStage.EVALUATE, STARTED_AT))
                .extracting(Run::id)
                .containsExactly(later.id(), atStart.id());
    }

    @Test
    void update_finishedRun_isFoundWithAllFields() {
        Run run = repository().insert(RunFixture.collect().startedAt(STARTED_AT).build());
        run.count(new RunCounters(40, 12, 3, 9, 7, 25, 2, 4, 0, 0, null));
        run.mark(RunMark.LIMIT);
        run.fail("jobs.ch answered 503 three times", FINISHED_AT);

        Run saved = repository().update(run);

        RunsAssert.assertThat(repository().findByStatus(RunStatus.FAILED))
                .singleElement()
                .hasSameStateAs(saved);
        RunAssert.assertThat(saved).hasSameStateExceptVersionAs(run);
    }

    @Test
    void insert_collectRunOfLaunch_isFoundWithLaunchAndTrigger() {
        Run stored = repository()
                .insert(RunFixture.collect()
                        .withTrigger(RunTrigger.SCHEDULE)
                        .startedAt(STARTED_AT)
                        .build());

        assertThat(repository().findById(stored.id()))
                .get(RunAssert.RUN)
                .extracting(Run::launchId, Run::trigger)
                .containsExactly("launch-1", RunTrigger.SCHEDULE);
    }

    @Test
    void update_evaluationRunSubmittedTo_isFoundWithLastSubmission() {
        Run run = repository()
                .insert(RunFixture.evaluation(RunStage.FILTER)
                        .startedAt(STARTED_AT)
                        .build());
        run.submitted(3, 0, FINISHED_AT);

        Run saved = repository().update(run);

        assertThat(repository().findById(saved.id())).get(RunAssert.RUN).hasSameStateAs(saved);
        assertThat(saved.lastSubmittedAt()).isEqualTo(FINISHED_AT);
    }

    @Test
    void insert_evaluationRunWithModel_isFoundWithIt() {
        Run stored = repository()
                .insert(RunFixture.evaluation(RunStage.RATING)
                        .withModel("claude-sonnet-5-5")
                        .startedAt(STARTED_AT)
                        .build());

        assertThat(repository().findById(stored.id())).get(RunAssert.RUN).hasModel("claude-sonnet-5-5");
    }

    @Test
    void findLatest_severalStages_returnsLatestStartOfStage() {
        repository()
                .insert(RunFixture.collect()
                        .startedAt(STARTED_AT)
                        .succeededAt(STARTED_AT.plusSeconds(30))
                        .build());
        Run latest = repository()
                .insert(RunFixture.collect()
                        .withSource("linkedin")
                        .startedAt(STARTED_AT.plusSeconds(60))
                        .succeededAt(STARTED_AT.plusSeconds(90))
                        .build());
        repository()
                .insert(RunFixture.evaluation(RunStage.FILTER)
                        .startedAt(STARTED_AT.plusSeconds(120))
                        .build());

        assertThat(repository().findLatest(RunStage.COLLECT))
                .get()
                .extracting(Run::id)
                .isEqualTo(latest.id());
    }

    @Test
    void findLatest_ofSource_returnsLatestStartOfThatSource() {
        repository()
                .insert(RunFixture.cvReview()
                        .startedAt(STARTED_AT)
                        .endedAt(FINISHED_AT, StopReason.DONE, null)
                        .build());
        Run latest =
                repository().insert(RunFixture.cvReview().startedAt(FINISHED_AT).build());
        repository()
                .insert(RunFixture.cvFit("vacancy-1")
                        .startedAt(FINISHED_AT.plusSeconds(60))
                        .build());

        assertThat(repository().findLatest(RunStage.CV, "general"))
                .get(RunAssert.RUN)
                .hasSameStateAs(latest);
    }

    @Test
    void insert_cvAdviceCall_isReadBackWhole() {
        Run stored = repository()
                .insert(RunFixture.cvFit("vacancy-1")
                        .withModel("claude-sonnet-5-5")
                        .withUsage("claude-sonnet-5-5", "0.04")
                        .endedAt(FINISHED_AT, StopReason.OUTDATED, null)
                        .build());

        RunAssert.assertThat(repository().findById(stored.id()).orElseThrow()).hasSameStateAs(stored);
    }

    @Test
    void insert_collectRunWithCardCheck_isReadBackWhole() {
        Run stored = repository()
                .insert(RunFixture.collect()
                        .withCardModel("claude-haiku-5-5")
                        .withUsage("claude-haiku-5-5", "0.04")
                        .withUsage("claude-x", null)
                        .withCardCounters(40, 25, 5, 2)
                        .withCardOutcome(CardCheckOutcome.LIMIT_COST)
                        .succeededAt(FINISHED_AT)
                        .build());

        RunAssert.assertThat(repository().findById(stored.id()).orElseThrow()).hasSameStateAs(stored);
    }

    @Test
    void insert_secondCallOfTheSameTarget_throwsDuplicate() {
        repository().insert(RunFixture.cvReview().startedAt(STARTED_AT).build());

        assertThatThrownBy(() -> repository()
                        .insert(RunFixture.cvReview().startedAt(FINISHED_AT).build()))
                .isInstanceOf(DuplicateRunException.class);
    }

    @Test
    void findLatest_noRunOfStage_isEmpty() {
        repository()
                .insert(RunFixture.collect()
                        .startedAt(STARTED_AT)
                        .succeededAt(STARTED_AT.plusSeconds(30))
                        .build());

        assertThat(repository().findLatest(RunStage.RATING)).isEmpty();
    }

    @Test
    void update_evaluationRun_isFoundWithItsCounters() {
        Run run = repository()
                .insert(RunFixture.evaluation(RunStage.RATING)
                        .startedAt(STARTED_AT)
                        .build());
        run.count(RunCounters.evaluation(12, 10, 4));

        Run saved = repository().update(run);

        assertThat(repository().findById(run.id())).get(RunAssert.RUN).hasSameStateAs(saved);
    }

    @Test
    void update_unknownId_throwsConcurrentUpdate() {
        Run unknown = Run.restore(new RunSnapshot(
                UNKNOWN_ID,
                RunStage.COLLECT,
                "jobsch",
                false,
                null,
                RunTrigger.MANUAL,
                RunState.RUNNING,
                RunCounters.ZERO,
                Set.of(),
                List.of(),
                STARTED_AT,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                0L,
                List.of()));

        assertThatThrownBy(() -> repository().update(unknown)).isInstanceOf(ConcurrentUpdateException.class);
    }

    @Test
    void update_storedVersion_returnsNextVersion() {
        Run run = repository().insert(RunFixture.collect().startedAt(STARTED_AT).build());
        run.count(new RunCounters(1, 1, 0, 1, 0, 1, 0, 0, 0, 0, null));

        assertThat(repository().update(run).version()).isEqualTo(run.version() + 1);
    }

    @Test
    void update_staleVersion_throwsConcurrentUpdate() {
        Run run = repository().insert(RunFixture.collect().startedAt(STARTED_AT).build());
        repository().update(run);
        run.succeed(FINISHED_AT);

        assertThatThrownBy(() -> repository().update(run)).isInstanceOf(ConcurrentUpdateException.class);
    }

    @Test
    void insert_secondRunningOfSameSource_throwsDuplicate() {
        repository().insert(RunFixture.collect().startedAt(STARTED_AT).build());

        assertThatThrownBy(() -> repository()
                        .insert(RunFixture.collect().startedAt(FINISHED_AT).build()))
                .isInstanceOf(DuplicateRunException.class);
    }

    @Test
    void insert_secondRunningOfSameStageWithoutSource_throwsDuplicate() {
        repository()
                .insert(RunFixture.evaluation(RunStage.FILTER)
                        .startedAt(STARTED_AT)
                        .build());

        assertThatThrownBy(() -> repository()
                        .insert(RunFixture.evaluation(RunStage.FILTER)
                                .startedAt(FINISHED_AT)
                                .build()))
                .isInstanceOf(DuplicateRunException.class);
    }

    @Test
    void insert_runningOfAgentWhileBuiltInRecordOfStageRuns_isStored() {
        repository()
                .insert(RunFixture.evaluation(RunStage.FILTER)
                        .withBuiltInRunId(BUILT_IN_RUN_ID)
                        .startedAt(STARTED_AT)
                        .build());

        assertThat(repository()
                        .insert(RunFixture.evaluation(RunStage.FILTER)
                                .startedAt(FINISHED_AT)
                                .build())
                        .id())
                .isNotBlank();
    }

    @Test
    void insert_secondRunningOfSameStageAndBuiltInRun_throwsDuplicate() {
        repository()
                .insert(RunFixture.evaluation(RunStage.FILTER)
                        .withBuiltInRunId(BUILT_IN_RUN_ID)
                        .startedAt(STARTED_AT)
                        .build());

        assertThatThrownBy(() -> repository()
                        .insert(RunFixture.evaluation(RunStage.FILTER)
                                .withBuiltInRunId(BUILT_IN_RUN_ID)
                                .startedAt(FINISHED_AT)
                                .build()))
                .isInstanceOf(DuplicateRunException.class);
    }

    @Test
    void insert_runningAfterFinishedOfSameStage_isStored() {
        Run first = repository()
                .insert(RunFixture.evaluation(RunStage.FILTER)
                        .startedAt(STARTED_AT)
                        .build());
        first.succeed(FINISHED_AT);
        repository().update(first);

        assertThat(repository()
                        .insert(RunFixture.evaluation(RunStage.FILTER)
                                .startedAt(FINISHED_AT)
                                .build())
                        .id())
                .isNotBlank();
    }

    @Test
    void insert_runningOfOtherStage_isStored() {
        repository()
                .insert(RunFixture.evaluation(RunStage.FILTER)
                        .startedAt(STARTED_AT)
                        .build());

        assertThat(repository()
                        .insert(RunFixture.evaluation(RunStage.RATING)
                                .startedAt(STARTED_AT)
                                .build())
                        .id())
                .isNotBlank();
    }

    @Test
    void findById_storedRun_returnsIt() {
        Run stored =
                repository().insert(RunFixture.collect().startedAt(STARTED_AT).build());

        assertThat(repository().findById(stored.id())).get(RunAssert.RUN).hasSameStateAs(stored);
    }

    @Test
    void findById_unknownId_returnsEmpty() {
        assertThat(repository().findById(UNKNOWN_ID)).isEmpty();
    }

    @Test
    void findByStatus_running_returnsOldestFirst() {
        repository()
                .insert(RunFixture.collect()
                        .withSource("linkedin")
                        .startedAt(FINISHED_AT)
                        .build());
        repository().insert(RunFixture.collect().startedAt(STARTED_AT).build());

        List<Run> running = repository().findByStatus(RunStatus.RUNNING);

        assertThat(running).extracting(Run::source).containsExactly("jobsch", "linkedin");
    }

    @Test
    void findLastAttempt_severalRuns_returnsLatestStartOfSource() {
        repository()
                .insert(RunFixture.collect()
                        .startedAt(STARTED_AT)
                        .succeededAt(STARTED_AT.plusSeconds(30))
                        .build());
        Run latest =
                repository().insert(RunFixture.collect().startedAt(FINISHED_AT).build());
        repository()
                .insert(RunFixture.collect()
                        .withSource("linkedin")
                        .startedAt(FINISHED_AT.plusSeconds(60))
                        .build());

        assertThat(repository().findLastAttempt("jobsch")).map(Run::id).contains(latest.id());
    }

    @Test
    void findLastAttempt_latestSkipped_returnsRunBeforeIt() {
        Run attempt = repository()
                .insert(RunFixture.collect()
                        .startedAt(STARTED_AT)
                        .succeededAt(STARTED_AT.plusSeconds(30))
                        .build());
        Run skipped =
                repository().insert(RunFixture.collect().startedAt(FINISHED_AT).build());
        skipped.mark(RunMark.SKIPPED);
        skipped.fail("skipped", FINISHED_AT);
        repository().update(skipped);

        assertThat(repository().findLastAttempt("jobsch")).map(Run::id).contains(attempt.id());
    }

    @Test
    void findLastAttempt_noRunOfSource_returnsEmpty() {
        repository()
                .insert(RunFixture.collect()
                        .withSource("linkedin")
                        .startedAt(STARTED_AT)
                        .build());

        assertThat(repository().findLastAttempt("jobsch")).isEmpty();
    }

    @Test
    void update_blockedRun_isFoundWithRetryAfter() {
        Run run = repository().insert(RunFixture.collect().startedAt(STARTED_AT).build());
        run.blocked(FINISHED_AT.plusSeconds(3600));
        run.succeed(FINISHED_AT);

        Run saved = repository().update(run);

        assertThat(repository().findById(saved.id())).get(RunAssert.RUN).hasRetryAfter(FINISHED_AT.plusSeconds(3600));
    }

    @Test
    void update_blockedRun_isFoundWithRefusal() {
        Run run = repository().insert(RunFixture.collect().startedAt(STARTED_AT).build());
        run.blocked(null, new RunRefusal(2, 9, List.of("X-Li-Uuid"), 1));
        run.succeed(FINISHED_AT);

        Run saved = repository().update(run);

        assertThat(repository().findById(saved.id()))
                .get(RunAssert.RUN)
                .hasRefusal(new RunRefusal(2, 9, List.of("X-Li-Uuid"), 1));
    }

    @Test
    void findRecentAttempts_mixedRuns_returnsThoseWithRequestsOrBlockedLatestFirst() {
        Run answered = repository()
                .insert(RunFixture.collect()
                        .withRequests(5)
                        .dryRun()
                        .startedAt(STARTED_AT)
                        .succeededAt(STARTED_AT.plusSeconds(30))
                        .build());
        repository()
                .insert(RunFixture.collect()
                        .startedAt(STARTED_AT.plusSeconds(60))
                        .failedAt(STARTED_AT.plusSeconds(60), "interrupted")
                        .build());
        Run blocked = repository()
                .insert(RunFixture.collect()
                        .withMarks(RunMark.BLOCKED)
                        .startedAt(STARTED_AT.plusSeconds(120))
                        .succeededAt(STARTED_AT.plusSeconds(150))
                        .build());
        repository()
                .insert(RunFixture.collect()
                        .withMarks(RunMark.SKIPPED)
                        .startedAt(STARTED_AT.plusSeconds(180))
                        .failedAt(STARTED_AT.plusSeconds(180), "skipped")
                        .build());
        repository()
                .insert(RunFixture.collect()
                        .withSource("linkedin")
                        .withRequests(5)
                        .startedAt(STARTED_AT.plusSeconds(240))
                        .succeededAt(STARTED_AT.plusSeconds(270))
                        .build());
        repository()
                .insert(RunFixture.evaluation(RunStage.FILTER)
                        .startedAt(STARTED_AT.plusSeconds(300))
                        .build());

        assertThat(repository().findRecentAttempts("jobsch", 4))
                .extracting(Run::id)
                .containsExactly(blocked.id(), answered.id());
    }

    @Test
    void findRecentAttempts_moreThanTheLimit_returnsTheLatest() {
        repository()
                .insert(RunFixture.collect()
                        .withRequests(1)
                        .startedAt(STARTED_AT)
                        .succeededAt(STARTED_AT.plusSeconds(30))
                        .build());
        Run second = repository()
                .insert(RunFixture.collect()
                        .withRequests(1)
                        .startedAt(STARTED_AT.plusSeconds(60))
                        .succeededAt(STARTED_AT.plusSeconds(90))
                        .build());
        Run third = repository()
                .insert(RunFixture.collect()
                        .withRequests(1)
                        .startedAt(STARTED_AT.plusSeconds(120))
                        .succeededAt(STARTED_AT.plusSeconds(150))
                        .build());

        assertThat(repository().findRecentAttempts("jobsch", 2))
                .extracting(Run::id)
                .containsExactly(third.id(), second.id());
    }

    @Test
    void findRecentSearched_laterRunsIncomplete_returnsLatestOkOfSource() {
        Run searched = repository()
                .insert(RunFixture.collect()
                        .withMarks(RunMark.PAGE_CAP, RunMark.LIMIT)
                        .startedAt(STARTED_AT)
                        .succeededAt(STARTED_AT.plusSeconds(30))
                        .build());
        repository()
                .insert(RunFixture.collect()
                        .withMarks(RunMark.BLOCKED)
                        .startedAt(STARTED_AT.plusSeconds(60))
                        .succeededAt(STARTED_AT.plusSeconds(90))
                        .build());
        repository()
                .insert(RunFixture.collect()
                        .withMarks(RunMark.BUDGET)
                        .startedAt(STARTED_AT.plusSeconds(120))
                        .succeededAt(STARTED_AT.plusSeconds(150))
                        .build());
        repository()
                .insert(RunFixture.collect()
                        .withMarks(RunMark.SKIPPED)
                        .startedAt(STARTED_AT.plusSeconds(180))
                        .succeededAt(STARTED_AT.plusSeconds(180))
                        .build());
        repository()
                .insert(RunFixture.collect()
                        .dryRun()
                        .startedAt(STARTED_AT.plusSeconds(240))
                        .succeededAt(STARTED_AT.plusSeconds(270))
                        .build());
        repository()
                .insert(RunFixture.collect()
                        .startedAt(STARTED_AT.plusSeconds(300))
                        .failedAt(STARTED_AT.plusSeconds(330), "jobs.ch answered 503")
                        .build());
        repository()
                .insert(RunFixture.collect()
                        .withSource("linkedin")
                        .startedAt(STARTED_AT.plusSeconds(360))
                        .succeededAt(STARTED_AT.plusSeconds(390))
                        .build());
        repository()
                .insert(RunFixture.collect()
                        .startedAt(STARTED_AT.plusSeconds(420))
                        .build());
        repository()
                .insert(RunFixture.collect()
                        .withMarks(RunMark.EMPTY)
                        .startedAt(STARTED_AT.plusSeconds(480))
                        .succeededAt(STARTED_AT.plusSeconds(510))
                        .build());
        repository()
                .insert(RunFixture.collect()
                        .withMarks(RunMark.STOPPED)
                        .startedAt(STARTED_AT.plusSeconds(540))
                        .succeededAt(STARTED_AT.plusSeconds(570))
                        .build());

        assertThat(repository().findRecentSearched("jobsch", 2))
                .extracting(Run::id)
                .containsExactly(searched.id());
    }

    @Test
    void findRecentSearched_moreThanTheLimit_returnsTheLatest() {
        repository()
                .insert(RunFixture.collect()
                        .startedAt(STARTED_AT)
                        .succeededAt(STARTED_AT.plusSeconds(30))
                        .build());
        Run second = repository()
                .insert(RunFixture.collect()
                        .startedAt(STARTED_AT.plusSeconds(60))
                        .succeededAt(STARTED_AT.plusSeconds(90))
                        .build());
        Run third = repository()
                .insert(RunFixture.collect()
                        .startedAt(STARTED_AT.plusSeconds(120))
                        .succeededAt(STARTED_AT.plusSeconds(150))
                        .build());

        assertThat(repository().findRecentSearched("jobsch", 2))
                .extracting(Run::id)
                .containsExactly(third.id(), second.id());
    }

    @Test
    void findRecentSearched_onlyBlockedRun_returnsEmpty() {
        repository()
                .insert(RunFixture.collect()
                        .withMarks(RunMark.BLOCKED)
                        .startedAt(STARTED_AT)
                        .succeededAt(STARTED_AT.plusSeconds(30))
                        .build());

        assertThat(repository().findRecentSearched("jobsch", 2)).isEmpty();
    }

    @Test
    void findRecentSearched_onlyThrottledRun_returnsEmpty() {
        repository()
                .insert(RunFixture.collect()
                        .withMarks(RunMark.THROTTLED)
                        .startedAt(STARTED_AT)
                        .succeededAt(STARTED_AT.plusSeconds(30))
                        .build());

        assertThat(repository().findRecentSearched("jobsch", 2)).isEmpty();
    }

    @Test
    void findSearchedSince_runsBeforeAndAfter_returnsCompleteSearchesAfterEarliestFirst() {
        repository()
                .insert(RunFixture.collect()
                        .startedAt(STARTED_AT)
                        .succeededAt(STARTED_AT.plusSeconds(30))
                        .build());
        repository()
                .insert(RunFixture.collect()
                        .startedAt(STARTED_AT.plusSeconds(120))
                        .succeededAt(STARTED_AT.plusSeconds(150))
                        .build());
        repository()
                .insert(RunFixture.collect()
                        .startedAt(STARTED_AT.plusSeconds(60))
                        .succeededAt(STARTED_AT.plusSeconds(90))
                        .build());

        assertThat(repository().findSearchedSince("jobsch", STARTED_AT))
                .containsExactly(STARTED_AT.plusSeconds(60), STARTED_AT.plusSeconds(120));
    }

    @Test
    void findSearchedSince_stoppedAtPageCap_returnsIt() {
        repository()
                .insert(RunFixture.collect()
                        .withMarks(RunMark.PAGE_CAP)
                        .startedAt(STARTED_AT.plusSeconds(60))
                        .succeededAt(STARTED_AT.plusSeconds(90))
                        .build());

        assertThat(repository().findSearchedSince("jobsch", STARTED_AT)).containsExactly(STARTED_AT.plusSeconds(60));
    }

    @Test
    void findSearchedSince_incompleteDryOrOtherSource_returnsEmpty() {
        repository()
                .insert(RunFixture.collect()
                        .withMarks(RunMark.EMPTY)
                        .startedAt(STARTED_AT.plusSeconds(60))
                        .succeededAt(STARTED_AT.plusSeconds(90))
                        .build());
        repository()
                .insert(RunFixture.collect()
                        .dryRun()
                        .startedAt(STARTED_AT.plusSeconds(120))
                        .succeededAt(STARTED_AT.plusSeconds(150))
                        .build());
        repository()
                .insert(RunFixture.collect()
                        .withSource("linkedin")
                        .startedAt(STARTED_AT.plusSeconds(180))
                        .succeededAt(STARTED_AT.plusSeconds(210))
                        .build());
        repository()
                .insert(RunFixture.collect()
                        .startedAt(STARTED_AT.plusSeconds(240))
                        .build());
        repository()
                .insert(RunFixture.collect()
                        .withMarks(RunMark.STOPPED)
                        .startedAt(STARTED_AT.plusSeconds(300))
                        .succeededAt(STARTED_AT.plusSeconds(330))
                        .build());

        assertThat(repository().findSearchedSince("jobsch", STARTED_AT)).isEmpty();
    }

    @Test
    void findLatestCollected_laterRunsFailedDryBlockedOrSkipped_returnsLatestOk() {
        Run collected = repository()
                .insert(RunFixture.collect()
                        .startedAt(STARTED_AT)
                        .succeededAt(STARTED_AT.plusSeconds(30))
                        .build());
        Run failed = RunFixture.collect()
                .withSource("linkedin")
                .startedAt(STARTED_AT.plusSeconds(60))
                .build();
        failed.fail("blocked", STARTED_AT.plusSeconds(90));
        repository().insert(failed);
        repository()
                .insert(RunFixture.collect()
                        .dryRun()
                        .startedAt(STARTED_AT.plusSeconds(120))
                        .succeededAt(STARTED_AT.plusSeconds(150))
                        .build());
        Run skipped = RunFixture.collect()
                .withSource("swissdevjobs")
                .startedAt(STARTED_AT.plusSeconds(180))
                .build();
        skipped.mark(RunMark.SKIPPED);
        skipped.succeed(STARTED_AT.plusSeconds(180));
        repository().insert(skipped);
        repository()
                .insert(RunFixture.collect()
                        .withSource("linkedin")
                        .startedAt(STARTED_AT.plusSeconds(200))
                        .withMarks(RunMark.BLOCKED)
                        .succeededAt(STARTED_AT.plusSeconds(210))
                        .build());
        repository()
                .insert(RunFixture.collect()
                        .startedAt(STARTED_AT.plusSeconds(240))
                        .build());

        assertThat(repository().findLatestCollected()).map(Run::id).contains(collected.id());
    }

    @ParameterizedTest
    @EnumSource(
            value = RunMark.class,
            names = {"EMPTY", "THROTTLED", "BUDGET", "STOPPED"})
    void findLatestCollected_okRunStoppedShortOrEmpty_returnsIt(RunMark mark) {
        Run run = repository()
                .insert(RunFixture.collect()
                        .startedAt(STARTED_AT)
                        .withMarks(mark)
                        .succeededAt(FINISHED_AT)
                        .build());

        assertThat(repository().findLatestCollected()).map(Run::id).contains(run.id());
    }

    @Test
    void findLatestCollected_okRunsOfSeveralSources_returnsLatestStart() {
        repository()
                .insert(RunFixture.collect()
                        .startedAt(STARTED_AT)
                        .succeededAt(STARTED_AT.plusSeconds(30))
                        .build());
        Run latest = repository()
                .insert(RunFixture.collect()
                        .withSource("swissdevjobs")
                        .startedAt(FINISHED_AT)
                        .succeededAt(FINISHED_AT.plusSeconds(30))
                        .build());

        assertThat(repository().findLatestCollected()).map(Run::id).contains(latest.id());
    }

    @Test
    void findLatestCollected_onlyEvaluationRuns_isEmpty() {
        Run rating =
                RunFixture.evaluation(RunStage.RATING).startedAt(STARTED_AT).build();
        rating.succeed(FINISHED_AT);
        repository().insert(rating);

        assertThat(repository().findLatestCollected()).isEmpty();
    }

    @Test
    void findRecent_severalRuns_returnsLatestStartFirst() {
        repository().insert(RunFixture.collect().startedAt(STARTED_AT).build());
        repository()
                .insert(RunFixture.collect()
                        .withSource("linkedin")
                        .startedAt(FINISHED_AT)
                        .build());

        ResultPage<Run> page = repository().findRecent(new Paging(0, 10));

        assertThat(page.items()).extracting(Run::source).containsExactly("linkedin", "jobsch");
    }

    @Test
    void findRecent_secondPage_returnsRestWithTotal() {
        repository().insert(RunFixture.collect().startedAt(STARTED_AT).build());
        repository()
                .insert(RunFixture.collect()
                        .withSource("linkedin")
                        .startedAt(STARTED_AT.plusSeconds(60))
                        .build());
        repository()
                .insert(RunFixture.collect()
                        .withSource("swissdevjobs")
                        .startedAt(STARTED_AT.plusSeconds(120))
                        .build());

        ResultPage<Run> page = repository().findRecent(new Paging(1, 2));

        assertThat(page)
                .extracting(p -> p.items().stream().map(Run::source).toList(), ResultPage::total)
                .containsExactly(List.of("jobsch"), 3L);
    }

    private Run launched(String source, String launchId, RunTrigger trigger, Instant startedAt) {
        Run run = repository()
                .insert(RunFixture.collect()
                        .withSource(source)
                        .withLaunchId(launchId)
                        .withTrigger(trigger)
                        .startedAt(startedAt)
                        .build());
        run.succeed(startedAt.plusSeconds(30));
        return repository().update(run);
    }

    private Run submitted(RunStage stage, Instant startedAt) {
        Run run = repository()
                .insert(RunFixture.evaluation(stage).startedAt(startedAt).build());
        run.submitted(1, 0, startedAt.plusSeconds(60));
        run.succeed(startedAt.plusSeconds(120));
        return repository().update(run);
    }

    @Test
    void findLatestSubmitted_latestWithoutSubmission_returnsTheOneBefore() {
        Run earlier = submitted(RunStage.FILTER, STARTED_AT);
        repository()
                .insert(RunFixture.evaluation(RunStage.FILTER)
                        .startedAt(FINISHED_AT)
                        .build());

        assertThat(repository().findLatestSubmitted(RunStage.FILTER))
                .get()
                .extracting(Run::id)
                .isEqualTo(earlier.id());
    }

    @Test
    void findLatestSubmitted_onlyOtherStageSubmitted_isEmpty() {
        submitted(RunStage.RATING, STARTED_AT);

        assertThat(repository().findLatestSubmitted(RunStage.FILTER)).isEmpty();
    }

    @Test
    void findRecentOfStage_mixedStages_returnsOnlyThatStageLatestFirst() {
        repository()
                .insert(RunFixture.collect()
                        .startedAt(STARTED_AT)
                        .succeededAt(STARTED_AT.plusSeconds(30))
                        .build());
        Run first = submitted(RunStage.FILTER, STARTED_AT);
        Run second = submitted(RunStage.FILTER, FINISHED_AT);
        submitted(RunStage.RATING, FINISHED_AT);

        ResultPage<Run> page = repository().findRecent(RunStage.FILTER, new Paging(0, 10));

        assertThat(page)
                .extracting(p -> p.items().stream().map(Run::id).toList(), ResultPage::total)
                .containsExactly(List.of(second.id(), first.id()), 2L);
    }

    @Test
    void findLaunches_runsOfOneLaunch_comeTogetherOrderedBySource() {
        launched("linkedin", "launch-1", RunTrigger.MANUAL, STARTED_AT);
        launched("jobsch", "launch-1", RunTrigger.MANUAL, STARTED_AT);
        launched("jobsch", "launch-2", RunTrigger.SCHEDULE, FINISHED_AT);

        ResultPage<List<Run>> page = repository().findLaunches(new Paging(0, 10));

        assertThat(page.items())
                .extracting(launch -> launch.stream()
                        .map(run -> run.launchId() + " " + run.source())
                        .toList())
                .containsExactly(List.of("launch-2 jobsch"), List.of("launch-1 jobsch", "launch-1 linkedin"));
        assertThat(page.total()).isEqualTo(2);
    }

    @Test
    void findLaunches_runWithoutLaunch_isALaunchOfItsOwn() {
        Run old = repository()
                .insert(RunFixture.collect()
                        .withoutLaunch()
                        .startedAt(STARTED_AT)
                        .succeededAt(STARTED_AT.plusSeconds(30))
                        .build());
        repository()
                .insert(RunFixture.collect()
                        .withoutLaunch()
                        .withSource("linkedin")
                        .startedAt(STARTED_AT)
                        .succeededAt(STARTED_AT.plusSeconds(30))
                        .build());
        launched("jobsch", "launch-1", RunTrigger.MANUAL, FINISHED_AT);

        ResultPage<List<Run>> page = repository().findLaunches(new Paging(0, 10));

        assertThat(page.total()).isEqualTo(3);
        assertThat(page.items()).allSatisfy(launch -> assertThat(launch).hasSize(1));
        assertThat(page.items())
                .flatExtracting(launch -> launch)
                .extracting(Run::id)
                .contains(old.id());
    }

    @Test
    void findLaunches_secondPage_returnsOlderLaunchesAndSkipsEvaluation() {
        launched("jobsch", "launch-1", RunTrigger.MANUAL, STARTED_AT);
        launched("jobsch", "launch-2", RunTrigger.MANUAL, STARTED_AT.plusSeconds(60));
        launched("jobsch", "launch-3", RunTrigger.MANUAL, STARTED_AT.plusSeconds(120));
        submitted(RunStage.FILTER, FINISHED_AT);

        ResultPage<List<Run>> page = repository().findLaunches(new Paging(1, 2));

        assertThat(page.items())
                .extracting(launch -> launch.getFirst().launchId())
                .containsExactly("launch-1");
        assertThat(page.total()).isEqualTo(3);
    }

    @Test
    void findLaunches_noCollectRun_isEmpty() {
        submitted(RunStage.FILTER, STARTED_AT);

        assertThat(repository().findLaunches(new Paging(0, 10)))
                .extracting(ResultPage::items, ResultPage::total)
                .containsExactly(List.of(), 0L);
    }

    @Test
    void update_runWaitingForSearch_isFoundWithItsNextAttempt() {
        NextAttempt next =
                NextAttemptFixture.create().ofSearch("java", "Zurich", 2).build();
        Run run = repository().insert(RunFixture.collect().build());
        run.planNext(next);

        Run saved = repository().update(run);

        assertThat(repository().findById(saved.id())).get(RunAssert.RUN).isWaitingFor(next);
    }

    @Test
    void insert_runWaitingForPosting_isFoundWithItsNextAttempt() {
        NextAttempt next = NextAttemptFixture.create()
                .withReason(WaitReason.PAUSE)
                .ofPosting("4000000101")
                .withAttempt(1)
                .build();

        Run stored = repository().insert(RunFixture.collect().waitingFor(next).build());

        assertThat(repository().findById(stored.id())).get(RunAssert.RUN).isWaitingFor(next);
    }

    @Test
    void update_waitingRunInterrupted_isFoundWithoutTheNextAttempt() {
        Run run = repository()
                .insert(RunFixture.collect()
                        .waitingFor(NextAttemptFixture.create().build())
                        .build());
        run.fail("interrupted", FINISHED_AT);

        Run saved = repository().update(run);

        assertThat(repository().findById(saved.id()))
                .get()
                .extracting(Run::state)
                .isEqualTo(new RunState.Finished(RunStatus.FAILED, FINISHED_AT));
    }

    static Stream<NextRun> pauses() {
        return Stream.of(
                new NextRun.Interval(FINISHED_AT),
                new NextRun.Blocked(FINISHED_AT, 2, 3),
                new NextRun.Blocked(FINISHED_AT, 1, null));
    }

    @ParameterizedTest
    @MethodSource("pauses")
    void findById_pausedRun_keepsWhyItWasSkipped(NextRun next) {
        Run stored = repository().insert(RunFixture.collect().paused(next, 360).build());

        assertThat(repository().findById(stored.id())).get(RunAssert.RUN).wasPaused(next, 360);
    }

    @Test
    void findLaunches_runWithRequests_hasOnlyTheLastAndItsRefusalStatus() {
        Run stored = repository().insert(refusedOnTheSecondRequest());

        List<List<Run>> launches = repository().findLaunches(new Paging(0, 10)).items();

        RunsAssert.assertThat(launches.getFirst())
                .singleElement()
                .hasJournal(stored.requests().getLast())
                .hasRefusalStatus(999);
    }

    @Test
    void findRecent_runWithRequests_hasOnlyTheLast() {
        Run stored = repository().insert(refusedOnTheSecondRequest());

        RunsAssert.assertThat(repository().findRecent(new Paging(0, 10)).items())
                .singleElement()
                .hasJournal(stored.requests().getLast());
    }

    @Test
    void findRecentOfStage_runWithRequests_hasOnlyTheLast() {
        Run stored = repository().insert(refusedOnTheSecondRequest());

        RunsAssert.assertThat(repository()
                        .findRecent(RunStage.COLLECT, new Paging(0, 10))
                        .items())
                .singleElement()
                .hasJournal(stored.requests().getLast());
    }

    @Test
    void findRecentAttempts_runWithRequests_hasOnlyTheLast() {
        Run stored = repository().insert(refusedOnTheSecondRequest());

        RunsAssert.assertThat(repository().findRecentAttempts("jobsch", 4))
                .singleElement()
                .hasJournal(stored.requests().getLast());
    }

    @Test
    void update_runOfAList_isRefusedAndKeepsItsRequests() {
        Run stored = repository().insert(refusedOnTheSecondRequest());
        Run listed = repository()
                .findRecent(RunStage.COLLECT, new Paging(0, 10))
                .items()
                .getFirst();

        assertThatThrownBy(() -> repository().update(listed)).isInstanceOf(IllegalArgumentException.class);
        assertThat(repository().findById(stored.id())).get(RunAssert.RUN).hasSameStateAs(stored);
    }

    private static Run refusedOnTheSecondRequest() {
        SourceRequest answered = SourceRequestFixture.create()
                .ofSearch("java", null, 1)
                .withFound(10)
                .build();
        SourceRequest refused = SourceRequestFixture.create()
                .withN(2)
                .ofSearch("java", null, 2)
                .answered(999, RequestOutcome.BLOCKED)
                .build();
        return RunFixture.collect()
                .withRequests(2)
                .withJournal(answered, refused)
                .blockedBy(new RunRefusal(2, 9, List.of(), 2))
                .succeeded()
                .build();
    }

    @ParameterizedTest
    @EnumSource(
            value = RunMark.class,
            names = {"SKIPPED", "BLOCKED"})
    void findLatestCollected_stoppedRunWithoutASearch_returnsIt(RunMark mark) {
        Run run = repository()
                .insert(RunFixture.collect()
                        .startedAt(STARTED_AT)
                        .withMarks(RunMark.STOPPED, mark)
                        .succeededAt(FINISHED_AT)
                        .build());

        assertThat(repository().findLatestCollected()).map(Run::id).contains(run.id());
    }

    @Test
    void findLaunch_runsOfSeveralLaunches_returnsItsOwnOrderedBySource() {
        launched("linkedin", "launch-1", RunTrigger.MANUAL, STARTED_AT);
        launched("jobsch", "launch-1", RunTrigger.MANUAL, STARTED_AT);
        launched("jobsch", "launch-2", RunTrigger.MANUAL, FINISHED_AT);

        assertThat(repository().findLaunch("launch-1"))
                .extracting(run -> run.launchId() + " " + run.source())
                .containsExactly("launch-1 jobsch", "launch-1 linkedin");
    }

    @Test
    void findLaunch_oldRunWithoutLaunch_isFoundByItsId() {
        Run old = repository()
                .insert(RunFixture.collect().withoutLaunch().succeeded().build());

        assertThat(repository().findLaunch(old.id())).extracting(Run::id).containsExactly(old.id());
    }

    @ParameterizedTest
    @ValueSource(strings = {UNKNOWN_ID, "launch-9"})
    void findLaunch_unknownLaunch_isEmpty(String launchId) {
        assertThat(repository().findLaunch(launchId)).isEmpty();
    }

    @Test
    void isStopRequested_runNotAsked_isFalse() {
        Run run = repository().insert(RunFixture.collect().build());

        assertThat(repository().isStopRequested(run.id())).isFalse();
    }

    @Test
    void update_collectRunAskedToStop_isFoundAsked() {
        NextAttempt next = NextAttemptFixture.create().build();
        Run run = repository().insert(RunFixture.collect().waitingFor(next).build());
        run.requestStop();

        repository().update(run);

        assertThat(repository().isStopRequested(run.id())).isTrue();
        assertThat(repository().findById(run.id()))
                .get(RunAssert.RUN)
                .isCollecting(true)
                .isWaitingFor(next);
    }
}
