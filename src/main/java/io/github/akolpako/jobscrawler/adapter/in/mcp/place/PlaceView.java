package io.github.akolpako.jobscrawler.adapter.in.mcp.place;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpKeys;
import io.github.akolpako.jobscrawler.domain.place.Place;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/** A place with what it stands in. */
public record PlaceView(
        String id,
        String kind,
        String name,
        @Nullable String code,
        @Nullable String parentId) {

    public static PlaceView from(Place place) {
        return new PlaceView(
                Objects.requireNonNull(place.id(), "a stored place has an id"),
                McpKeys.of(place.kind()),
                place.name(),
                place.code(),
                place.parentId());
    }
}
