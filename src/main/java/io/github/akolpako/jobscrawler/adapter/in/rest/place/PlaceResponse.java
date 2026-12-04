package io.github.akolpako.jobscrawler.adapter.in.rest.place;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.place.PlaceKind;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A place as stored.
 *
 * @param code                the ISO code of a country ({@code CH}) or a region ({@code CH-ZG}); {@code null} for a
 *                            city or a district
 * @param parentId            {@code null} for a country
 * @param possibleDuplicateOf the place it may be; {@code null} when there is none or the user said they differ
 */
record PlaceResponse(
        String id,
        @KeysOf(PlaceKind.class) String kind,
        String name,
        @Nullable String code,
        @Nullable String parentId,
        @Nullable String possibleDuplicateOf,
        @KeysOf(Actor.class) String by,
        Instant createdAt,
        long version) {

    static PlaceResponse from(Place place) {
        return new PlaceResponse(
                Objects.requireNonNull(place.id(), "a stored place has an id"),
                ApiKeys.of(place.kind()),
                place.name(),
                place.code(),
                place.parentId(),
                place.possibleDuplicateOf(),
                ApiKeys.of(place.by()),
                place.createdAt(),
                Objects.requireNonNull(place.version(), "version"));
    }
}
