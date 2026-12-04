package io.github.akolpako.jobscrawler.adapter.in.rest.place;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.application.port.in.place.FoundPlace;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.place.PlaceKind;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A country, region or city the server knows and the places do not have yet.
 *
 * @param kind        {@code country}, {@code region}, {@code city} or {@code city_and_region}: a city and the
 *                    region of its name, one line in the places
 * @param code        the code of a country or a region (of the region for {@code city_and_region})
 * @param matched     the other name it was found by ({@code Lucerne}); {@code null} when its own name matched
 * @param region      the name of the region a city stands in; {@code null} when it has none
 * @param country     the ISO 3166 code of its country
 * @param countryName the English name of its country
 * @param path        the path that stores it with {@code POST /api/places}
 * @param adds        what that path stores above it, from the country down
 * @param newCountry  whether its country is new, so that its towns are downloaded then
 */
record FoundBody(
        @KeysOf(values = {"country", "region", "city", "district", "city_and_region"})
        String kind,

        String name,
        @Nullable String code,
        @Nullable String matched,
        @Nullable String region,
        String country,
        String countryName,
        List<StepBody> path,
        List<NewPlaceBody> adds,
        boolean newCountry) {

    static FoundBody from(FoundPlace found) {
        String kind = found.withRegion() ? "city_and_region" : ApiKeys.of(found.kind());
        boolean newCountry = found.kind() == PlaceKind.COUNTRY
                || found.adds().stream().anyMatch(place -> place.kind() == PlaceKind.COUNTRY);
        return new FoundBody(
                kind,
                found.name(),
                found.code(),
                found.matched(),
                found.region(),
                found.country(),
                Place.countryName(found.country()),
                found.path().stream().map(StepBody::from).toList(),
                found.adds().stream().map(NewPlaceBody::from).toList(),
                newCountry);
    }
}
