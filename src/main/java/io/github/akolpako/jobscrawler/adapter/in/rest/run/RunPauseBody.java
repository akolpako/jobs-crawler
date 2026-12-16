package io.github.akolpako.jobscrawler.adapter.in.rest.run;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.domain.run.NextRun;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunState;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * Why a run was skipped without a request: its source was paused. The values are those of the time of the skip.
 *
 * @param reason             {@code interval} (the minimum interval had not passed) or {@code blocked} (the cooldown
 *                           after blocks), as {@code nextRunReason} of a source
 * @param allowedFrom        the moment from which a run is allowed
 * @param minIntervalMinutes the minimum interval of the source
 * @param blockedInARow      how many attempts in a row the site had blocked; {@code null} unless {@code reason} is
 *                           {@code blocked}
 */
public record RunPauseBody(
        @KeysOf(values = {"interval", "blocked"}) String reason,
        Instant allowedFrom,
        int minIntervalMinutes,
        @Nullable Integer blockedInARow) {

    static @Nullable RunPauseBody from(Run run) {
        if (!(run.state() instanceof RunState.Paused paused)) {
            return null;
        }
        int minutes = paused.minIntervalMinutes();
        return switch (paused.next()) {
            case NextRun.Interval interval -> new RunPauseBody("interval", interval.at(), minutes, null);
            case NextRun.Blocked blocked -> new RunPauseBody("blocked", blocked.at(), minutes, blocked.inARow());
        };
    }
}
