package io.github.akolpako.jobscrawler.adapter.in.rest.evaluation;

import io.github.akolpako.jobscrawler.application.port.out.evaluation.PlacesOutcome;
import java.util.List;

/**
 * What a call of the filter answered on the places of its batch.
 *
 * @param asked    how many spellings the batch holds
 * @param answered how many answers on them the server could read
 * @param wrong    the spellings still without a right answer
 */
record CallPlacesBody(int asked, int answered, List<WrongPlaceBody> wrong) {

    static CallPlacesBody from(PlacesOutcome places) {
        return new CallPlacesBody(
                places.asked(),
                places.answered(),
                places.wrong().stream().map(WrongPlaceBody::from).toList());
    }
}
