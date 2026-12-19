package io.github.akolpako.jobscrawler.domain.run;

import org.jspecify.annotations.Nullable;

/**
 * What a run did. A collection run counts the first eight, an evaluation run ({@code filter}, {@code rating}) only
 * {@code taken}, {@code submitted} and {@code rejected}.
 *
 * @param found         cards returned by the searches
 * @param unseen        cards not seen before
 * @param titleRejected unseen cards rejected by the title rules
 * @param saved         vacancies stored
 * @param fetched       vacancy texts downloaded
 * @param requests      requests sent to the source, retries included
 * @param closed        vacancies found taken down by the employer or that no search showed for long, see
 *                      {@link io.github.akolpako.jobscrawler.domain.vacancy.UnseenPeriod}
 * @param merged        vacancies of the source the check for duplicates of the run merged into an earlier one; a
 *                      merge the user makes is not counted
 * @param taken         vacancies handed out in batches
 * @param submitted     vacancies whose verdict was accepted
 * @param rejected      those of {@code submitted} the verdict filtered out; {@code null} for a run that is not of the
 *                      stage {@code filter} or {@code rating}, and for one opened before they were counted
 */
public record RunCounters(
        int found,
        int unseen,
        int titleRejected,
        int saved,
        int fetched,
        int requests,
        int closed,
        int merged,
        int taken,
        int submitted,
        @Nullable Integer rejected) {

    public static final RunCounters ZERO = new RunCounters(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, null);

    public RunCounters {
        if (found < 0
                || unseen < 0
                || titleRejected < 0
                || saved < 0
                || fetched < 0
                || requests < 0
                || closed < 0
                || merged < 0
                || taken < 0
                || submitted < 0
                || rejected != null && rejected < 0) {
            throw new IllegalArgumentException("Counters must not be negative");
        }
    }

    /** The counters of an evaluation run. */
    public static RunCounters evaluation(int taken, int submitted, @Nullable Integer rejected) {
        return new RunCounters(0, 0, 0, 0, 0, 0, 0, 0, taken, submitted, rejected);
    }
}
