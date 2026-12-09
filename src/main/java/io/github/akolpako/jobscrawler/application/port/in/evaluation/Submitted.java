package io.github.akolpako.jobscrawler.application.port.in.evaluation;

import io.github.akolpako.jobscrawler.application.port.in.place.SpellingOutcome;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.util.List;

/**
 * What a submission changed.
 *
 * @param accepted the vacancies as stored with their verdicts
 * @param skipped  ids of vacancies of the batch that no longer wait for this stage (the user blocked the company
 *                 meanwhile); their verdicts are dropped
 * @param pending  vacancies of the batch still without a verdict; the batch is closed at zero
 * @param places     what became of each answer on a spelling of the batch, in the order given
 * @param unanswered keys of the spellings the batch still held, and the call did not answer, when its last verdict
 *                   came in; freed at once for the next batch. Empty while vacancies of the batch wait for a verdict
 */
public record Submitted(
        List<Vacancy> accepted,
        List<String> skipped,
        int pending,
        List<SpellingOutcome> places,
        List<String> unanswered) {

    /** Verdicts without answers on spellings. */
    public Submitted(List<Vacancy> accepted, List<String> skipped, int pending) {
        this(accepted, skipped, pending, List.of());
    }

    /** Verdicts and answers, no spelling freed. */
    public Submitted(List<Vacancy> accepted, List<String> skipped, int pending, List<SpellingOutcome> places) {
        this(accepted, skipped, pending, places, List.of());
    }

    public Submitted {
        accepted = List.copyOf(accepted);
        skipped = List.copyOf(skipped);
        places = List.copyOf(places);
        unanswered = List.copyOf(unanswered);
    }
}
