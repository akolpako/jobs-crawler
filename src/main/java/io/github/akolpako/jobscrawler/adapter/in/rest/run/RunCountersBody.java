package io.github.akolpako.jobscrawler.adapter.in.rest.run;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.akolpako.jobscrawler.domain.run.RunCounters;
import org.jspecify.annotations.Nullable;

/**
 * A collect run fills the first eight, an evaluation run {@code taken}, {@code submitted} and {@code rejected}.
 * {@code new} is the number of cards not seen before, the name the database uses; {@code requests} counts retries too.
 *
 * @param closed    vacancies the collect run found taken down by the employer or closed because no search showed
 *                  them for long
 * @param merged    vacancies of the source the collect run merged as duplicates into an earlier one; 0 also in a
 *                  run stored before they were counted
 * @param taken     vacancies handed out to the agent in batches
 * @param submitted vacancies whose verdict the server accepted
 * @param rejected  those of {@code submitted} the verdict filtered out, so the others passed or were rated;
 *                  {@code null} when not counted: a run that is not of the stage {@code filter} or {@code rating},
 *                  and one opened before they were counted
 */
record RunCountersBody(
        int found,
        @JsonProperty("new") int unseen,
        int titleRejected,
        int saved,
        int fetched,
        int requests,
        int closed,
        int merged,
        int taken,
        int submitted,
        @Nullable Integer rejected) {

    static RunCountersBody from(RunCounters counters) {
        return new RunCountersBody(
                counters.found(),
                counters.unseen(),
                counters.titleRejected(),
                counters.saved(),
                counters.fetched(),
                counters.requests(),
                counters.closed(),
                counters.merged(),
                counters.taken(),
                counters.submitted(),
                counters.rejected());
    }
}
