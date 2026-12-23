package io.github.akolpako.jobscrawler.adapter.in.rest.pipeline;

import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @param launchId       the launch collecting now, to stop it by; {@code null} when nothing runs
 * @param stopping       the user asked every source still running to stop
 * @param sources        the sources collecting now
 * @param waitingForText stored cards whose text is not downloaded yet
 * @param lastRunAt      start of the latest collect run; {@code null} before the first one
 * @param companyBlocked filtered out because the company is blocked
 * @param merged         postings merged into an earlier vacancy
 */
record CollectStageBody(
        String key,
        boolean running,
        @Nullable String launchId,
        boolean stopping,
        boolean problem,
        int waitingForUser,
        @Nullable Integer waitingForAgent,
        List<CollectingSourceBody> sources,
        int waitingForText,
        @Nullable Instant lastRunAt,
        int titleRejected,
        int companyBlocked,
        int merged) {}
