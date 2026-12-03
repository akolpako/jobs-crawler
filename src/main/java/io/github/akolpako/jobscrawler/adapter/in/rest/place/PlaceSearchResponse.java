package io.github.akolpako.jobscrawler.adapter.in.rest.place;

import io.github.akolpako.jobscrawler.application.port.in.place.PlaceSearch;
import java.util.List;

/**
 * What a search of places found.
 *
 * @param known the stored places, by name
 * @param found what the server knows beyond them, in the order to show
 * @param more  how many more the server knows: the user types another letter
 */
record PlaceSearchResponse(List<KnownBody> known, List<FoundBody> found, int more) {

    static PlaceSearchResponse from(PlaceSearch search) {
        return new PlaceSearchResponse(
                search.known().stream().map(KnownBody::from).toList(),
                search.found().stream().map(FoundBody::from).toList(),
                search.more());
    }
}
