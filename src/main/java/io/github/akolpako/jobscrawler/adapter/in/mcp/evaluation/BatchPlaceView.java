package io.github.akolpako.jobscrawler.adapter.in.mcp.evaluation;

import io.github.akolpako.jobscrawler.domain.place.CityPlaces.PlacePath;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.place.PlaceKind;
import org.jspecify.annotations.Nullable;

/**
 * A recognised place of a vacancy of a batch; the built-in prompts carry the same JSON.
 *
 * @param country the ISO 3166-1 code
 * @param region  the ISO 3166-2 code; {@code null} for a country or a city with no region
 * @param city    the name of the city; {@code null} for a country or a region
 */
record BatchPlaceView(
        @Nullable String country,
        @Nullable String region,
        @Nullable String city) {

    static BatchPlaceView from(PlacePath path) {
        return new BatchPlaceView(
                path.ofKind(PlaceKind.COUNTRY).map(Place::code).orElse(null),
                path.ofKind(PlaceKind.REGION).map(Place::code).orElse(null),
                path.ofKind(PlaceKind.CITY).map(Place::name).orElse(null));
    }
}
