package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.port.out.collect.LimitResets;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.run.BlockStreak;
import io.github.akolpako.jobscrawler.domain.run.NextRun;
import io.github.akolpako.jobscrawler.domain.run.Run;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * The pause before a source's next run: {@code limits.minIntervalMinutes} since its latest attempt and the cooldown
 * after blocks in a row, whichever ends later. Failed, interrupted and dry runs count too: a server restarting in a
 * loop must not send a collection to the site on every start. A reset of the limits by hand lifts both.
 */
public final class SourceCooldown {

    private SourceCooldown() {}

    /** See {@link NextRun#after}. */
    static Optional<NextRun> until(RunRepository runs, LimitResets resets, SourceConfig config, Instant now) {
        Instant lastStart =
                runs.findLastAttempt(config.id()).map(Run::startedAt).orElse(null);
        Instant lastReset = resets.last(config.id()).orElse(null);
        List<Run> attempts = runs.findRecentAttempts(config.id(), BlockStreak.ATTEMPTS_READ);
        return NextRun.after(config.limits().minInterval(), lastStart, lastReset, attempts, now);
    }

    /** The streak that ends with the source's latest attempt, see {@link BlockStreak#of}. */
    public static Optional<BlockStreak> blocks(RunRepository runs, LimitResets resets, String source) {
        return BlockStreak.of(
                runs.findRecentAttempts(source, BlockStreak.ATTEMPTS_READ),
                resets.last(source).orElse(null));
    }
}
