package io.github.akolpako.jobscrawler.adapter.in.rest.vacancy;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult;
import io.github.akolpako.jobscrawler.domain.vacancy.Lease;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * @param step      the evaluation step of the batch: {@code filter} or {@code rating}
 * @param expiresAt the batch holds the vacancy until this moment
 */
record LeaseBody(
        String batchId, @KeysOf(FilterResult.Step.class) String step, Instant expiresAt) {

    static @Nullable LeaseBody from(@Nullable Lease lease) {
        return lease == null
                ? null
                : new LeaseBody(
                        lease.batchId(),
                        ApiKeys.of(
                                lease.queue() == VacancyStatus.PASSED
                                        ? FilterResult.Step.RATING
                                        : FilterResult.Step.FILTER),
                        lease.expiresAt());
    }
}
