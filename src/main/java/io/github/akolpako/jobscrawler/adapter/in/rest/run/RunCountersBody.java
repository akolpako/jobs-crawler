package io.github.akolpako.jobscrawler.adapter.in.rest.run;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.akolpako.jobscrawler.domain.run.RunCounters;

/**
 * A collect run fills the first seven, an evaluation run {@code taken} and {@code submitted}. {@code new} is the
 * number of cards not seen before, the name the database uses; {@code requests} counts retries too.
 *
 * @param closed    vacancies the collect run found taken down by the employer
 * @param taken     vacancies handed out to the agent in batches
 * @param submitted vacancies whose verdict the server accepted
 */
record RunCountersBody(
        int found,
        @JsonProperty("new") int unseen,
        int titleRejected,
        int saved,
        int fetched,
        int requests,
        int closed,
        int taken,
        int submitted) {

    static RunCountersBody from(RunCounters counters) {
        return new RunCountersBody(
                counters.found(),
                counters.unseen(),
                counters.titleRejected(),
                counters.saved(),
                counters.fetched(),
                counters.requests(),
                counters.closed(),
                counters.taken(),
                counters.submitted());
    }
}
