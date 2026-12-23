package io.github.akolpako.jobscrawler.adapter.in.rest.run;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.application.port.in.run.RunRequests;
import io.github.akolpako.jobscrawler.domain.run.NextAttempt;
import io.github.akolpako.jobscrawler.domain.run.RequestEndpoint;
import io.github.akolpako.jobscrawler.domain.run.RunState;
import io.github.akolpako.jobscrawler.domain.run.WaitReason;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * The attempt a running run sends next.
 *
 * @param reason      {@code pause} between two requests, or a repeat after the site was {@code unavailable} or showed
 *                    its check ({@code throttled})
 * @param at          when the attempt is sent
 * @param secondsLeft until then by the server's clock; 0 when the attempt is being sent
 * @param pauseSeconds the whole wait for the attempt, from the moment it began; {@code null} in a run stored before it
 *                    was recorded
 * @param endpoint    {@code search} or {@code posting}
 * @param target      {@code page=2} for a search, the posting's id
 * @param search      {@code null} when the request is not a search
 * @param attempt     the attempt of the same request, from 1
 */
record RunNextAttemptBody(
        @KeysOf(WaitReason.class) String reason,
        Instant at,
        long secondsLeft,
        @Nullable Long pauseSeconds,
        @KeysOf(RequestEndpoint.class) String endpoint,
        String target,
        @Nullable RunSearchBody search,
        int attempt) {

    static @Nullable RunNextAttemptBody from(RunRequests run) {
        return run.state() instanceof RunState.Running(NextAttempt next, boolean ignored) && next != null
                ? new RunNextAttemptBody(
                        ApiKeys.of(next.reason()),
                        next.at(),
                        next.secondsLeft(run.readAt()),
                        next.pauseSeconds(),
                        ApiKeys.of(next.endpoint()),
                        next.target(),
                        RunSearchBody.from(next.search()),
                        next.attempt())
                : null;
    }
}
