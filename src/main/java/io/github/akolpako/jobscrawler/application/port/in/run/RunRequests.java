package io.github.akolpako.jobscrawler.application.port.in.run;

import io.github.akolpako.jobscrawler.application.port.out.shared.ResultPage;
import io.github.akolpako.jobscrawler.domain.run.RunState;
import io.github.akolpako.jobscrawler.domain.run.SourceRequest;
import java.time.Instant;

/**
 * What a run asked its site for so far and, while it goes, what it waits for.
 *
 * @param readAt   the time of the server when the run was read, to count the wait from
 * @param requests newest first
 */
public record RunRequests(RunState state, Instant readAt, ResultPage<SourceRequest> requests) {}
