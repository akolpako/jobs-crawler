package io.github.akolpako.jobscrawler.application.port.out.evaluation;

import java.util.List;

/**
 * What a call of the filter answered on the places of its batch.
 *
 * @param asked    how many spellings the batch holds
 * @param answered how many answers on them the server could read
 * @param wrong    the spellings still without a right answer, by key, and what is wrong
 */
public record PlacesOutcome(int asked, int answered, List<InvalidPart> wrong) {

    /** A call that asks about no place. */
    public static final PlacesOutcome NONE = new PlacesOutcome(0, 0, List.of());

    public PlacesOutcome {
        if (asked < 0 || answered < 0) {
            throw new IllegalArgumentException("negative count of places");
        }
        wrong = List.copyOf(wrong);
    }
}
