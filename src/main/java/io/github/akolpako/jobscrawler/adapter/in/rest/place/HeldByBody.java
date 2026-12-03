package io.github.akolpako.jobscrawler.adapter.in.rest.place;

import io.github.akolpako.jobscrawler.domain.place.PlaceHolds;
import java.util.List;

/**
 * What keeps a place from being deleted: nothing when all are {@code false} and {@code sources} is empty.
 *
 * @param sources the names of the sources with a location linked to it
 */
record HeldByBody(boolean vacancies, boolean spellings, boolean places, List<String> sources) {

    static HeldByBody from(PlaceHolds holds) {
        return new HeldByBody(holds.vacancies(), holds.spellings(), holds.places(), holds.sources());
    }
}
