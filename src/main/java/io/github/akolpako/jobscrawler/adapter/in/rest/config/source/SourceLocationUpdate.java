package io.github.akolpako.jobscrawler.adapter.in.rest.config.source;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.InvalidRequestException;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestRefusal;
import io.github.akolpako.jobscrawler.domain.config.SourceLocation;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;

/**
 * A location as the UI sends it: a place just chosen comes without a query and the server names it after the place;
 * a location read before comes back with its query, which is kept as it is.
 */
record SourceLocationUpdate(
        @Nullable String query, @Nullable String placeId) {

    SourceLocation toDomain(Function<String, SourceLocation> atPlace) {
        String sent = query;
        String place = placeId;
        if (sent != null) {
            return new SourceLocation(sent, place);
        }
        if (place == null) {
            throw new InvalidRequestException(RestRefusal.LOCATION_NEEDS_PLACE.with());
        }
        return atPlace.apply(place);
    }
}
