package io.github.akolpako.jobscrawler.domain.vacancy;

import io.github.akolpako.jobscrawler.domain.shared.Texts;
import java.time.Instant;
import java.util.Objects;

/**
 * A vacancy handed out in an evaluation batch. Nobody clears a lease that ran out: it is simply no
 * longer live, and the vacancy is free again.
 *
 * @param batchId         the batch the vacancy belongs to
 * @param queue           the status the vacancy waited in when it was leased: {@link VacancyStatus#FETCHED} for the
 *                        hard filters, {@link VacancyStatus#PASSED} for the rating
 * @param criteriaVersion the criteria version the batch was handed out with
 * @param expiresAt       the lease is live until this moment
 */
public record Lease(String batchId, VacancyStatus queue, int criteriaVersion, Instant expiresAt) {

    public Lease {
        Texts.requireNonBlank(batchId, "batchId");
        Objects.requireNonNull(queue, "queue");
        Objects.requireNonNull(expiresAt, "expiresAt");
    }

    /** Not run out on {@code now}; the criteria version does not count here. */
    public boolean unexpired(Instant now) {
        return now.isBefore(expiresAt);
    }

    /** Holds the vacancy in {@code queue}: not run out and made with the {@code activeCriteria}. */
    public boolean live(VacancyStatus queue, Instant now, int activeCriteria) {
        return this.queue == queue && unexpired(now) && criteriaVersion == activeCriteria;
    }
}
