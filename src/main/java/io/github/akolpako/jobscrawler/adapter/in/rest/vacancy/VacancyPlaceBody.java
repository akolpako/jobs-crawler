package io.github.akolpako.jobscrawler.adapter.in.rest.vacancy;

import io.github.akolpako.jobscrawler.domain.place.CityPlaces;
import io.github.akolpako.jobscrawler.domain.place.Place;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * A place the city of a vacancy stands for.
 *
 * @param code ISO 3166 of a country or ISO 3166-2 of a region; {@code null} for a city or a district
 * @param path the names from the country down to the place itself
 */
public record VacancyPlaceBody(
        String id, String name, @Nullable String code, List<String> path) {

    /** The places of a located city; none for any other. */
    public static List<VacancyPlaceBody> listOf(CityPlaces places) {
        return switch (places) {
            case CityPlaces.Located located ->
                located.places().stream().map(VacancyPlaceBody::of).toList();
            case CityPlaces.Remote _, CityPlaces.NoPlace _, CityPlaces.Unrecognised _ -> List.of();
        };
    }

    /** The key of the spelling of the city when it means remote work; {@code null} otherwise. */
    public static @Nullable String remoteSpelling(CityPlaces places) {
        return switch (places) {
            case CityPlaces.Remote remote -> remote.key();
            case CityPlaces.Located _, CityPlaces.NoPlace _, CityPlaces.Unrecognised _ -> null;
        };
    }

    /** The key of the spelling of the city when the user decided it gets no place; {@code null} otherwise. */
    public static @Nullable String noPlaceSpelling(CityPlaces places) {
        return switch (places) {
            case CityPlaces.NoPlace noPlace -> noPlace.key();
            case CityPlaces.Located _, CityPlaces.Remote _, CityPlaces.Unrecognised _ -> null;
        };
    }

    private static VacancyPlaceBody of(CityPlaces.PlacePath path) {
        Place place = path.place();
        return new VacancyPlaceBody(
                Objects.requireNonNull(place.id(), "a stored place has an id"),
                place.name(),
                place.code(),
                Stream.concat(path.above().stream(), Stream.of(place))
                        .map(Place::name)
                        .toList());
    }
}
