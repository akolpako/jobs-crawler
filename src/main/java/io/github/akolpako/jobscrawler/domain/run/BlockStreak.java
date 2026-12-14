package io.github.akolpako.jobscrawler.domain.run;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * The blocks of a source in a row and how long the source rests after them. The longer a site keeps refusing, the
 * longer the pause: without it a long ban would be knocked on every {@code minIntervalMinutes} from the user's IP.
 * The steps are the same for every source and are not settings.
 *
 * @param inARow     how many attempts in a row ended blocked, the latest included
 * @param until      when the source may be asked again
 * @param searchPage the search page the refused request of the latest block asked for
 *                   ({@link RunRefusal#searchPage()}); {@code null} when it was not a search or is not known
 */
public record BlockStreak(
        int inARow, Instant until, @Nullable Integer searchPage) {

    /** Attempts read back: a fourth block in a row already gives the longest pause. */
    public static final int ATTEMPTS_READ = 4;

    private static final List<Duration> STEPS =
            List.of(Duration.ofHours(6), Duration.ofHours(12), Duration.ofHours(24), Duration.ofHours(48));
    /** A {@code Retry-After} further than this from the block is taken as this. */
    private static final Duration LONGEST_RETRY_AFTER = Duration.ofDays(7);

    public BlockStreak {
        if (inARow < 1) {
            throw new IllegalArgumentException("A streak has at least one block: " + inARow);
        }
        Objects.requireNonNull(until, "until");
    }

    /**
     * The streak that ends with the latest attempt, or empty when it was not blocked. An attempt is a collect run that
     * sent requests: skipped runs and runs that ended before their first request neither end a streak nor extend it.
     * Any other attempt ends it, whatever its status: the site answered something other than a block. The pause runs
     * from the end of the latest blocked run, when the block came, to the later of its step and its
     * {@code Retry-After}. A reset of the source's limits by hand ends the streak: attempts started before it do not
     * count, so the next block after a reset rests the first step.
     *
     * @param attempts  the source's collect runs, latest start first
     * @param lastReset when the source's limits were last reset by hand; {@code null} when never
     */
    public static Optional<BlockStreak> of(List<Run> attempts, @Nullable Instant lastReset) {
        List<Run> sent = attempts.stream()
                .filter(run -> lastReset == null || run.startedAt().isAfter(lastReset))
                .filter(BlockStreak::sentRequests)
                .toList();
        int inARow = 0;
        while (inARow < sent.size() && sent.get(inARow).marks().contains(RunMark.BLOCKED)) {
            inARow++;
        }
        if (inARow == 0) {
            return Optional.empty();
        }
        Run latest = sent.getFirst();
        Instant blockedAt = latest.finishedAt().orElse(latest.startedAt());
        Instant stepEnd = blockedAt.plus(STEPS.get(Math.min(inARow, STEPS.size()) - 1));
        Instant until = later(stepEnd, retryAfter(latest.retryAfter(), blockedAt));
        return Optional.of(new BlockStreak(inARow, until, searchPage(latest)));
    }

    private static @Nullable Integer searchPage(Run blocked) {
        RunRefusal refusal = blocked.refusal();
        return refusal == null ? null : refusal.searchPage();
    }

    /** A blocked run always sent a request: the block came with an answer, even when an old run did not count it. */
    private static boolean sentRequests(Run run) {
        if (run.stage() != RunStage.COLLECT || run.marks().contains(RunMark.SKIPPED)) {
            return false;
        }
        return run.counters().requests() > 0 || run.marks().contains(RunMark.BLOCKED);
    }

    private static @Nullable Instant retryAfter(@Nullable Instant asked, Instant blockedAt) {
        if (asked == null) {
            return null;
        }
        Instant furthest = blockedAt.plus(LONGEST_RETRY_AFTER);
        return asked.isAfter(furthest) ? furthest : asked;
    }

    private static Instant later(Instant first, @Nullable Instant second) {
        return second != null && second.isAfter(first) ? second : first;
    }
}
