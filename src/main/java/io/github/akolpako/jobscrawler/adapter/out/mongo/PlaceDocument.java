package io.github.akolpako.jobscrawler.adapter.out.mongo;

import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.place.PlaceKind;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import java.time.Instant;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * @param nameKey             {@link Place#nameKey()}, unique among the places of its kind under the parent
 * @param code                absent for a city or a district; unique among the places that have one
 * @param parentId            absent for a country
 * @param possibleDuplicateOf absent unless the place looked like another one when it was made and may still be the same
 */
@Document(PlaceDocument.COLLECTION)
public record PlaceDocument(
        @Id String id,
        String kind,
        String name,
        String nameKey,
        @Nullable String code,
        @Nullable String parentId,
        @Nullable String possibleDuplicateOf,
        String by,
        Instant createdAt,
        @Version @Nullable Long version) {

    public static final String COLLECTION = "places";

    public static PlaceDocument from(Place place, String id) {
        return new PlaceDocument(
                id,
                Keys.of(place.kind()),
                place.name(),
                place.nameKey(),
                place.code(),
                place.parentId(),
                place.possibleDuplicateOf(),
                Keys.of(place.by()),
                place.createdAt(),
                place.version());
    }

    public Place toDomain() {
        return new Place(
                id,
                Keys.parse(PlaceKind.class, kind),
                name,
                code,
                parentId,
                possibleDuplicateOf,
                Keys.parse(Actor.class, by),
                createdAt,
                version);
    }
}
