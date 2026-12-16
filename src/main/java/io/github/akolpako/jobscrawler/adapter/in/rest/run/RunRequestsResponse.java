package io.github.akolpako.jobscrawler.adapter.in.rest.run;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.PageResponse;
import io.github.akolpako.jobscrawler.application.port.in.run.RunRequests;
import io.github.akolpako.jobscrawler.domain.run.RunState;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * The requests of one run.
 *
 * @param finishedAt {@code null} while the run is {@code running}
 * @param next       the attempt the run waits for or is sending; {@code null} while its last answer is being stored and
 *                   for a run that has ended
 * @param requests   every attempt sent, repeats included, newest first; empty for a run that kept no record of them
 */
record RunRequestsResponse(
        @KeysOf(RunStatus.class) String status,
        @Nullable Instant finishedAt,
        @Nullable RunNextAttemptBody next,
        PageResponse<RunRequestBody> requests) {

    static RunRequestsResponse from(RunRequests run) {
        return new RunRequestsResponse(
                ApiKeys.of(run.state().status()),
                run.state() instanceof RunState.Finished finished ? finished.at() : null,
                RunNextAttemptBody.from(run),
                PageResponse.of(run.requests(), RunRequestBody::from));
    }
}
