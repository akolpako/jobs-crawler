package io.github.akolpako.jobscrawler.adapter.in.rest.config.source;

import io.github.akolpako.jobscrawler.domain.config.SourceLocation;
import org.jspecify.annotations.Nullable;

/**
 * A location of a source.
 *
 * @param query   what the site gets; filled with the name of the place when it was chosen and kept when the place
 *                is renamed or merged
 * @param placeId {@code null} for a location not linked to a place
 */
record SourceLocationBody(String query, @Nullable String placeId) {

    static SourceLocationBody from(SourceLocation location) {
        return new SourceLocationBody(location.query(), location.placeId());
    }
}
