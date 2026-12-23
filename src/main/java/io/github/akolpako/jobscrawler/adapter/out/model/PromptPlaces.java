package io.github.akolpako.jobscrawler.adapter.out.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.github.akolpako.jobscrawler.domain.place.CityPlaces;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.place.PlaceKind;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * What the city of a vacancy stands for, as the prompts carry it next to the city, in the JSON of the batch the agent
 * reads. Both are left out when the city was not recognised; with a spelling that gets
 * no place the city is left out too ({@link CityPlaces#judgedCity}).
 *
 * @param places the places of the city; {@code null} unless it was recognised as places
 * @param remote {@code true} when the city means remote work; {@code null} otherwise
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
record PromptPlaces(
        @Nullable List<PlaceJson> places, @Nullable Boolean remote) {

    static PromptPlaces from(CityPlaces cityPlaces) {
        return switch (cityPlaces) {
            case CityPlaces.Located located ->
                new PromptPlaces(located.places().stream().map(PlaceJson::from).toList(), null);
            case CityPlaces.Remote _ -> new PromptPlaces(null, true);
            case CityPlaces.NoPlace _, CityPlaces.Unrecognised _ -> new PromptPlaces(null, null);
        };
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record PlaceJson(
            @Nullable String country,
            @Nullable String region,
            @Nullable String city) {

        static PlaceJson from(CityPlaces.PlacePath path) {
            return new PlaceJson(
                    path.ofKind(PlaceKind.COUNTRY).map(Place::code).orElse(null),
                    path.ofKind(PlaceKind.REGION).map(Place::code).orElse(null),
                    path.ofKind(PlaceKind.CITY).map(Place::name).orElse(null));
        }
    }
}
