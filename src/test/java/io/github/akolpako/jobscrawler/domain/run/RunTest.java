package io.github.akolpako.jobscrawler.domain.run;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.domain.assertion.RunAssert;
import io.github.akolpako.jobscrawler.domain.fixture.RunFixture;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

class RunTest {

    private static final Instant STARTED_AT = Instant.parse("2026-11-14T08:00:00Z");
    private static final Instant FINISHED_AT = Instant.parse("2026-11-14T08:10:00Z");
    private static final String HAIKU = "claude-haiku-5-5";

    @Test
    void start_stage_isRunningWithZeroCounters() {
        Run run = Run.start(RunStage.COLLECT, "jobsch", false, STARTED_AT);

        RunAssert.assertThat(run)
                .hasStatus(RunStatus.RUNNING)
                .hasCounters(RunCounters.ZERO)
                .hasFinishedAt(null);
    }

    @Test
    void takenBy_secondModel_keepsFirst() {
        Run run = RunFixture.evaluation(RunStage.FILTER).withModel(HAIKU).build();

        run.takenBy("claude-sonnet-5-5");

        RunAssert.assertThat(run).hasModel(HAIKU);
    }

    @Test
    void takenBy_paddedModel_storesItStripped() {
        Run run = RunFixture.evaluation(RunStage.FILTER).build();

        run.takenBy(" " + HAIKU + " ");

        RunAssert.assertThat(run).hasModel(HAIKU);
    }

    @ParameterizedTest
    @MethodSource("badModels")
    void checkModel_blankOrTooLong_throws(String model) {
        assertThatThrownBy(() -> Run.checkModel(model)).isInstanceOf(InvalidValueException.class);
    }

    @Test
    void takenBy_finishedRun_throws() {
        Run run = RunFixture.evaluation(RunStage.FILTER).succeeded().build();

        assertThatThrownBy(() -> run.takenBy(HAIKU)).isInstanceOf(IllegalTransitionException.class);
    }

    private static Stream<String> badModels() {
        return Stream.of(" ", "m".repeat(Run.MAX_MODEL + 1));
    }

    @Test
    void succeed_running_isOkWithFinishTime() {
        Run run = RunFixture.collect().startedAt(STARTED_AT).build();

        run.succeed(FINISHED_AT);

        RunAssert.assertThat(run).hasStatus(RunStatus.OK).hasFinishedAt(FINISHED_AT);
    }

    @Test
    void fail_running_isFailedWithError() {
        Run run = RunFixture.collect().startedAt(STARTED_AT).build();

        run.fail("interrupted by restart", FINISHED_AT);

        RunAssert.assertThat(run).hasFailedWith("interrupted by restart");
    }

    @Test
    void succeed_alreadyFinished_throws() {
        Run run = RunFixture.collect().startedAt(STARTED_AT).build();
        run.succeed(FINISHED_AT);

        assertThatThrownBy(() -> run.succeed(FINISHED_AT)).isInstanceOf(IllegalTransitionException.class);
    }

    @Test
    void mark_sameMarkTwice_keepsOne() {
        Run run = RunFixture.collect().startedAt(STARTED_AT).build();
        run.mark(RunMark.LIMIT);

        run.mark(RunMark.LIMIT);

        RunAssert.assertThat(run).hasMarks(RunMark.LIMIT);
    }

    @Test
    void blocked_running_isMarkedWithRetryAfter() {
        Run run = RunFixture.collect().startedAt(STARTED_AT).build();

        run.blocked(FINISHED_AT.plusSeconds(3600));

        RunAssert.assertThat(run).hasMarks(RunMark.BLOCKED).hasRetryAfter(FINISHED_AT.plusSeconds(3600));
    }

    @Test
    void blocked_withRefusal_keepsRefusal() {
        Run run = RunFixture.collect().startedAt(STARTED_AT).build();

        run.blocked(null, new RunRefusal(1, 0, List.of("Retry-After")));

        RunAssert.assertThat(run)
                .hasMarks(RunMark.BLOCKED)
                .hasRetryAfter(null)
                .hasRefusal(new RunRefusal(1, 0, List.of("Retry-After")));
    }

    @ParameterizedTest
    @CsvSource({"0, 5", "1, -1"})
    void refusal_outOfRange_throws(int request, long seconds) {
        List<String> headers = List.of();

        assertThatThrownBy(() -> new RunRefusal(request, seconds, headers))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void count_finished_throws() {
        Run run = RunFixture.collect().startedAt(STARTED_AT).build();
        run.succeed(FINISHED_AT);

        assertThatThrownBy(() -> run.count(new RunCounters(1, 1, 0, 1, 0, 2, 0, 0, 0)))
                .isInstanceOf(IllegalTransitionException.class);
    }
}
