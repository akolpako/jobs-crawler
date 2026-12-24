package io.github.akolpako.jobscrawler.domain.place;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/** What the city of a vacancy stands for, as lists and facts show it. */
public sealed interface CityPlaces {

    /** No city, or a spelling not marked as places nor as remote work yet. */
    CityPlaces UNRECOGNISED = new Unrecognised();

    /**
     * What a vacancy with {@code city} and the places {@code placeIds} stands for.
     *
     * @param tree   the stored places; a place gone from it is left out
     * @param states the states of the stored spellings by key; one missing counts as not recognised
     */
    static CityPlaces of(@Nullable String city, List<String> placeIds, PlaceTree tree, Map<String, AliasState> states) {
        List<PlacePath> places = placeIds.stream()
                .flatMap(id -> tree.byId(id).stream())
                .map(place -> PlacePath.of(tree.path(place)))
                .toList();
        if (!places.isEmpty()) {
            return new Located(places);
        }
        return PlaceKey.of(city)
                .flatMap(key -> Optional.ofNullable(states.get(key)).map(state -> withoutPlaces(key, state)))
                .orElse(UNRECOGNISED);
    }

    private static CityPlaces withoutPlaces(String key, AliasState state) {
        return switch (state) {
            case AliasState.Remote _ -> new Remote(key);
            case AliasState.NoPlace _ -> new NoPlace(key);
            case AliasState.Pending _, AliasState.Resolved _, AliasState.Unsure _, AliasState.Ambiguous _ ->
                UNRECOGNISED;
        };
    }

    /**
     * The city as whoever judges the vacancy sees it: {@code null} when its spelling gets no place, so that the place
     * is missing information and the text of the vacancy decides; otherwise {@code city} as the site wrote it.
     */
    default @Nullable String judgedCity(@Nullable String city) {
        return this instanceof NoPlace ? null : city;
    }

    /**
     * The ISO codes of the countries the places lie in; empty when the city names no place or one of its places lies
     * in no country, so that nothing is known to lie inside a country.
     */
    default Set<String> countries() {
        if (!(this instanceof Located located)) {
            return Set.of();
        }
        List<Optional<String>> codes = located.places().stream()
                .map(path -> path.ofKind(PlaceKind.COUNTRY).map(Place::code))
                .toList();
        if (codes.stream().anyMatch(Optional::isEmpty)) {
            return Set.of();
        }
        return codes.stream().map(Optional::orElseThrow).collect(Collectors.toUnmodifiableSet());
    }

    /** The places the spelling of the city names, in its order. */
    record Located(List<PlacePath> places) implements CityPlaces {
        public Located {
            places = List.copyOf(places);
            if (places.isEmpty()) {
                throw new IllegalArgumentException("A located city has a place");
            }
        }
    }

    /** @param key the key of the spelling of the city, which the user may unmark */
    record Remote(String key) implements CityPlaces {
        public Remote {
            Objects.requireNonNull(key, "key");
        }
    }

    /** @param key the key of the spelling of the city, which the user decided gets no place */
    record NoPlace(String key) implements CityPlaces {
        public NoPlace {
            Objects.requireNonNull(key, "key");
        }
    }

    /** See {@link #UNRECOGNISED}. */
    record Unrecognised() implements CityPlaces {}

    /**
     * A place with the places it stands in.
     *
     * @param above from the country down, without the place itself; empty for a country
     */
    record PlacePath(Place place, List<Place> above) {

        public PlacePath {
            Objects.requireNonNull(place, "place");
            above = List.copyOf(above);
        }

        /** The place of this kind that this one is or stands in, such as the country of a city. */
        public Optional<Place> ofKind(PlaceKind kind) {
            return Stream.concat(above.stream(), Stream.of(place))
                    .filter(part -> part.kind() == kind)
                    .findFirst();
        }

        /** @param upward the place and the places it stands in, from the place up, as {@link PlaceTree#path} gives */
        static PlacePath of(Collection<Place> upward) {
            List<Place> down = List.copyOf(upward).reversed();
            return new PlacePath(down.getLast(), down.subList(0, down.size() - 1));
        }
    }
}
