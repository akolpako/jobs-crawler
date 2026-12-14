package io.github.akolpako.jobscrawler.domain.run;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.domain.fixture.RunFixture;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class NextRunTest {

    private static final Instant STARTED_AT = Instant.parse("2026-11-21T19:00:00Z");
    private static final Instant BLOCKED_AT = Instant.parse("2026-11-21T19:20:00Z");
    private static final Instant NOW = Instant.parse("2026-11-21T20:00:00Z");
    private static final Duration SIX_HOURS = Duration.ofHours(6);
    private static final Duration TEN_HOURS = Duration.ofHours(10);
    private static final Run ANSWERED = RunFixture.collect()
            .withRequests(3)
            .startedAt(STARTED_AT)
            .succeededAt(BLOCKED_AT)
            .build();
    private static final Run BLOCKED = RunFixture.collect()
            .withRequests(3)
            .withMarks(RunMark.BLOCKED)
            .startedAt(STARTED_AT)
            .succeededAt(BLOCKED_AT)
            .build();

    @Test
    void after_answeredWithinTheInterval_waitsForTheInterval() {
        assertThat(NextRun.after(SIX_HOURS, STARTED_AT, null, List.of(ANSWERED), NOW))
                .contains(new NextRun.Interval(Instant.parse("2026-11-22T00:59:30Z")));
    }

    @Test
    void after_blockedWithTheSameInterval_waitsForTheCooldownFromTheBlock() {
        assertThat(NextRun.after(SIX_HOURS, STARTED_AT, null, List.of(BLOCKED), NOW))
                .contains(new NextRun.Blocked(Instant.parse("2026-11-22T01:19:30Z"), 1, null));
    }

    @Test
    void after_blockedWithALongerInterval_waitsForTheInterval() {
        assertThat(NextRun.after(TEN_HOURS, STARTED_AT, null, List.of(BLOCKED), NOW))
                .contains(new NextRun.Interval(Instant.parse("2026-11-22T04:59:30Z")));
    }

    @Test
    void after_blockedWithoutInterval_stillWaitsForTheCooldown() {
        assertThat(NextRun.after(Duration.ZERO, STARTED_AT, null, List.of(BLOCKED), NOW))
                .contains(new NextRun.Blocked(Instant.parse("2026-11-22T01:19:30Z"), 1, null));
    }

    @Test
    void after_answeredWithoutInterval_isEmpty() {
        assertThat(NextRun.after(Duration.ZERO, STARTED_AT, null, List.of(ANSWERED), NOW))
                .isEmpty();
    }

    @Test
    void after_noAttempt_isEmpty() {
        assertThat(NextRun.after(SIX_HOURS, null, null, List.of(), NOW)).isEmpty();
    }

    @Test
    void after_lessThanTheSlackBeforeTheCooldownEnds_isEmpty() {
        Instant almostOver = Instant.parse("2026-11-22T01:19:40Z");

        assertThat(NextRun.after(SIX_HOURS, STARTED_AT, null, List.of(BLOCKED), almostOver))
                .isEmpty();
    }

    @Test
    void after_answeredBeforeAReset_isEmpty() {
        assertThat(NextRun.after(SIX_HOURS, STARTED_AT, BLOCKED_AT, List.of(ANSWERED), NOW))
                .isEmpty();
    }

    @Test
    void after_answeredAfterAReset_waitsForTheInterval() {
        assertThat(NextRun.after(SIX_HOURS, STARTED_AT, STARTED_AT.minusSeconds(60), List.of(ANSWERED), NOW))
                .contains(new NextRun.Interval(Instant.parse("2026-11-22T00:59:30Z")));
    }

    @Test
    void after_blockedBeforeAReset_isEmpty() {
        assertThat(NextRun.after(SIX_HOURS, STARTED_AT, BLOCKED_AT, List.of(BLOCKED), NOW))
                .isEmpty();
    }

    @Test
    void after_resetWithoutInterval_isEmpty() {
        assertThat(NextRun.after(Duration.ZERO, STARTED_AT, BLOCKED_AT, List.of(ANSWERED), NOW))
                .isEmpty();
    }
}
