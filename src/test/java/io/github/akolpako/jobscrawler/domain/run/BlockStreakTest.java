package io.github.akolpako.jobscrawler.domain.run;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.domain.fixture.RunFixture;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

class BlockStreakTest {

    private static final Instant LAST_BLOCK = Instant.parse("2026-11-21T20:00:00Z");
    private static final Instant EARLIER = Instant.parse("2026-11-20T08:00:00Z");

    @ParameterizedTest
    @CsvSource({"1, 6", "2, 12", "3, 24", "4, 48", "5, 48"})
    void of_blocksInARow_restsForTheirStepFromTheLastBlock(int blocks, int hours) {
        List<Run> attempts = blocksInARow(blocks);

        assertThat(BlockStreak.of(attempts, null))
                .contains(new BlockStreak(blocks, LAST_BLOCK.plus(Duration.ofHours(hours)), null));
    }

    @Test
    void of_latestAttemptAnswered_isEmpty() {
        List<Run> attempts = List.of(answered(RunFixture.collect().startedAt(LAST_BLOCK)), blocked(EARLIER));

        assertThat(BlockStreak.of(attempts, null)).isEmpty();
    }

    @Test
    void of_noAttempts_isEmpty() {
        assertThat(BlockStreak.of(List.of(), null)).isEmpty();
    }

    static Stream<Arguments> answersOtherThanABlock() {
        Instant between = LAST_BLOCK.minus(Duration.ofHours(7));
        return Stream.of(
                Arguments.of("ok", answered(RunFixture.collect().startedAt(between))),
                Arguments.of(
                        "failed after 5xx",
                        RunFixture.collect()
                                .withRequests(3)
                                .startedAt(between)
                                .failedAt(between.plusSeconds(60), "jobs.ch answered 503")
                                .build()),
                Arguments.of(
                        "budget",
                        answered(RunFixture.collect().withMarks(RunMark.BUDGET).startedAt(between))),
                Arguments.of("dry run", answered(RunFixture.collect().dryRun().startedAt(between))));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("answersOtherThanABlock")
    void of_answerBetweenBlocks_endsTheStreak(String answer, Run between) {
        List<Run> attempts =
                List.of(blocked(LAST_BLOCK), between, blocked(EARLIER), blocked(EARLIER.minusSeconds(3600)));

        assertThat(BlockStreak.of(attempts, null)).map(BlockStreak::inARow).contains(1);
    }

    @Test
    void of_attemptWithoutRequestsBetweenBlocks_keepsTheStreak() {
        Run failedBeforeFirstRequest = RunFixture.collect()
                .startedAt(LAST_BLOCK.minus(Duration.ofHours(7)))
                .failedAt(LAST_BLOCK.minus(Duration.ofHours(7)), "Collection interrupted")
                .build();
        List<Run> attempts = List.of(blocked(LAST_BLOCK), failedBeforeFirstRequest, blocked(EARLIER));

        assertThat(BlockStreak.of(attempts, null)).map(BlockStreak::inARow).contains(2);
    }

    @Test
    void of_skippedRunsBetweenBlocks_areNotSeen() {
        Run skipped = RunFixture.collect()
                .withMarks(RunMark.SKIPPED)
                .startedAt(LAST_BLOCK.minusSeconds(60))
                .failedAt(LAST_BLOCK.minusSeconds(60), "cooling down")
                .build();
        List<Run> attempts = List.of(skipped, blocked(LAST_BLOCK.minus(Duration.ofHours(1))), blocked(EARLIER));

        assertThat(BlockStreak.of(attempts, null))
                .contains(
                        new BlockStreak(2, LAST_BLOCK.minus(Duration.ofHours(1)).plus(Duration.ofHours(12)), null));
    }

    @Test
    void of_blockedRunWithoutRequestsCounted_countsAsAnAttempt() {
        Run storedBeforeRequestsWereCounted = RunFixture.collect()
                .withMarks(RunMark.BLOCKED)
                .startedAt(LAST_BLOCK.minusSeconds(60))
                .succeededAt(LAST_BLOCK)
                .build();

        assertThat(BlockStreak.of(List.of(storedBeforeRequestsWereCounted), null))
                .contains(new BlockStreak(1, LAST_BLOCK.plus(Duration.ofHours(6)), null));
    }

    @Test
    void of_retryAfterLaterThanTheStep_restsUntilIt() {
        Instant retryAfter = LAST_BLOCK.plus(Duration.ofHours(30));
        Run blocked = blockedBy(RunFixture.collect().blockedWithRetryAfter(retryAfter));

        assertThat(BlockStreak.of(List.of(blocked), null)).contains(new BlockStreak(1, retryAfter, null));
    }

    @Test
    void of_retryAfterEarlierThanTheStep_restsForTheStep() {
        Run blocked = blockedBy(RunFixture.collect().blockedWithRetryAfter(LAST_BLOCK.plus(Duration.ofMinutes(5))));

        assertThat(BlockStreak.of(List.of(blocked), null))
                .contains(new BlockStreak(1, LAST_BLOCK.plus(Duration.ofHours(6)), null));
    }

    @Test
    void of_retryAfterBeyondSevenDays_restsSevenDays() {
        Run blocked = blockedBy(RunFixture.collect().blockedWithRetryAfter(LAST_BLOCK.plus(Duration.ofDays(30))));

        assertThat(BlockStreak.of(List.of(blocked), null))
                .contains(new BlockStreak(1, LAST_BLOCK.plus(Duration.ofDays(7)), null));
    }

    @Test
    void of_retryAfterOfAnEarlierBlock_isNotTaken() {
        Run earlier = RunFixture.collect()
                .withRequests(3)
                .blockedWithRetryAfter(LAST_BLOCK.plus(Duration.ofDays(3)))
                .startedAt(EARLIER)
                .succeededAt(EARLIER.plusSeconds(60))
                .build();

        assertThat(BlockStreak.of(List.of(blocked(LAST_BLOCK), earlier), null))
                .contains(new BlockStreak(2, LAST_BLOCK.plus(Duration.ofHours(12)), null));
    }

    @Test
    void of_blockedRunStillRunning_countsFromItsStart() {
        Run running = RunFixture.collect()
                .withRequests(3)
                .withMarks(RunMark.BLOCKED)
                .startedAt(LAST_BLOCK)
                .build();

        assertThat(BlockStreak.of(List.of(running), null))
                .contains(new BlockStreak(1, LAST_BLOCK.plus(Duration.ofHours(6)), null));
    }

    @Test
    void of_allBlocksBeforeAReset_isEmpty() {
        assertThat(BlockStreak.of(blocksInARow(2), LAST_BLOCK)).isEmpty();
    }

    @Test
    void of_blockAfterAReset_countsOnlyBlocksSinceTheReset() {
        Instant resetBetween = LAST_BLOCK.minus(Duration.ofHours(1));

        assertThat(BlockStreak.of(blocksInARow(3), resetBetween))
                .contains(new BlockStreak(1, LAST_BLOCK.plus(Duration.ofHours(6)), null));
    }

    @Test
    void of_latestBlockOnASearchPage_namesThatPage() {
        Run latest = blockedBy(RunFixture.collect().blockedBy(new RunRefusal(3, 21, List.of(), 2)));
        Run earlier = RunFixture.collect()
                .withRequests(3)
                .blockedBy(new RunRefusal(9, 90, List.of(), 7))
                .startedAt(EARLIER)
                .succeededAt(EARLIER.plusSeconds(60))
                .build();

        assertThat(BlockStreak.of(List.of(latest, earlier), null))
                .map(BlockStreak::searchPage)
                .contains(2);
    }

    @Test
    void of_latestBlockNotOnASearchPage_namesNoPage() {
        Run latest = blockedBy(RunFixture.collect().blockedBy(new RunRefusal(3, 21, List.of(), null)));

        assertThat(BlockStreak.of(List.of(latest), null))
                .hasValueSatisfying(streak -> assertThat(streak.searchPage()).isNull());
    }

    private static List<Run> blocksInARow(int blocks) {
        return IntStream.range(0, blocks)
                .mapToObj(i -> blocked(LAST_BLOCK.minus(Duration.ofHours(7L * i))))
                .toList();
    }

    private static Run blocked(Instant finishedAt) {
        return RunFixture.collect()
                .withRequests(3)
                .withMarks(RunMark.BLOCKED)
                .startedAt(finishedAt.minusSeconds(60))
                .succeededAt(finishedAt)
                .build();
    }

    private static Run blockedBy(RunFixture run) {
        return run.withRequests(3)
                .startedAt(LAST_BLOCK.minusSeconds(60))
                .succeededAt(LAST_BLOCK)
                .build();
    }

    private static Run answered(RunFixture run) {
        return run.withRequests(3).succeeded().build();
    }
}
