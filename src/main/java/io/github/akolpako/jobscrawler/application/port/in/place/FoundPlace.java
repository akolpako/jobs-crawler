package io.github.akolpako.jobscrawler.application.port.in.place;

import io.github.akolpako.jobscrawler.domain.place.PlaceKind;
import io.github.akolpako.jobscrawler.domain.place.PlaceStep;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * A country, region or city the server knows and the places do not have yet.
 *
 * @param kind       what it is; a region with a city of its name is that city, {@code withRegion}
 * @param withRegion whether it is a city and the region of its name, one line in the places
 * @param code       the code of a country or a region, of the region for a city with its region; {@code null} for
 *                   another city
 * @param matched    the other name it was found by; {@code null} when its own name matched
 * @param region     the name of the region a city stands in; {@code null} when it has none or for a region
 * @param country    the ISO 3166 code of its country
 * @param path       the path that stores it ({@code POST /api/places})
 * @param adds       the places that path stores above it, from the country down
 */
public record FoundPlace(
        PlaceKind kind,
        boolean withRegion,
        String name,
        @Nullable String code,
        @Nullable String matched,
        @Nullable String region,
        String country,
        List<PlaceStep> path,
        List<NewPlace> adds) {

    public FoundPlace {
        path = List.copyOf(path);
        adds = List.copyOf(adds);
    }
}
