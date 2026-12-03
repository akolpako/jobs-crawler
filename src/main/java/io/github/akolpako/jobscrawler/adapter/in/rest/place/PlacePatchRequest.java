package io.github.akolpako.jobscrawler.adapter.in.rest.place;

import io.github.akolpako.jobscrawler.application.port.in.place.PlaceEdit;
import org.jspecify.annotations.Nullable;

/**
 * A change of a place; what is absent stays. A code is not changed: it comes with the country or the region.
 *
 * @param name     the new name; a city and the region of its name are renamed together
 * @param parentId the place to move it into
 * @param distinct {@code true} when it differs from the place it looks like
 * @param version  the version read, required
 */
record PlacePatchRequest(
        @Nullable String name,
        @Nullable String parentId,
        @Nullable Boolean distinct,
        @Nullable Long version) {

    PlaceEdit toEdit() {
        return new PlaceEdit(name, parentId, Boolean.TRUE.equals(distinct));
    }
}
