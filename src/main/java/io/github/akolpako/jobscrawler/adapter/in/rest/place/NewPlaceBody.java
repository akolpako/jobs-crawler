package io.github.akolpako.jobscrawler.adapter.in.rest.place;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.application.port.in.place.NewPlace;
import io.github.akolpako.jobscrawler.domain.place.PlaceKind;
import org.jspecify.annotations.Nullable;

/**
 * A place a choice stores above the one chosen.
 *
 * @param kind {@code country} or {@code region}
 * @param code its ISO code
 */
record NewPlaceBody(
        @KeysOf(PlaceKind.class) String kind,
        String name,
        @Nullable String code) {

    static NewPlaceBody from(NewPlace place) {
        return new NewPlaceBody(ApiKeys.of(place.kind()), place.name(), place.code());
    }
}
