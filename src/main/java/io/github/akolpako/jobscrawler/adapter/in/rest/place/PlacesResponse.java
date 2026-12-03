package io.github.akolpako.jobscrawler.adapter.in.rest.place;

import io.github.akolpako.jobscrawler.application.port.in.place.PlaceOverview;
import java.util.List;

/**
 * The tree of places, flat: each place names its parent.
 *
 * @param places by kind from the country down, then by name
 */
record PlacesResponse(List<PlaceEntryResponse> places) {

    static PlacesResponse from(PlaceOverview overview) {
        return new PlacesResponse(
                overview.places().stream().map(PlaceEntryResponse::from).toList());
    }
}
