package io.github.akolpako.jobscrawler.application.place;

import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.place.PlaceKind;
import io.github.akolpako.jobscrawler.domain.place.PlaceTree;
import io.github.akolpako.jobscrawler.domain.place.Town;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * Finds the stored place another one may be the same as: one with a similar name, unless the directory knows the two
 * as different towns ({@code Urdorf} in Zürich and {@code Aadorf} in Thurgau). For one call.
 */
record LikelyDuplicates(PlaceTree tree, PlaceDirectory directory) {

    /** The stored place {@code place}, stored or not yet, may be the same as. */
    Optional<Place> of(Place place) {
        return of(place, stored -> true);
    }

    /** The same among the places {@code comparable} takes. */
    Optional<Place> of(Place place, Predicate<Place> comparable) {
        if (place.kind() == PlaceKind.REGION && place.by() == Actor.SYSTEM) {
            return Optional.empty();
        }
        return tree.similarTo(place, stored -> comparable.test(stored) && !differ(place, stored));
    }

    /**
     * Whether the directory knows both cities and no town that may be both. A place it does not know, a misspelt one
     * or one in a wrong region, may be any town.
     */
    boolean differ(Place one, Place other) {
        if (one.kind() != PlaceKind.CITY || other.kind() != PlaceKind.CITY) {
            return false;
        }
        Set<String> towns = townsOf(one);
        if (towns.isEmpty()) {
            return false;
        }
        Set<String> others = townsOf(other);
        return !others.isEmpty() && Collections.disjoint(towns, others);
    }

    /**
     * The ids of the towns {@code city} may be: every one of its name when it stands in no region. In a region the
     * directory must have one there; one whose region it does not know may be meant too.
     */
    private Set<String> townsOf(Place city) {
        List<Place> path = tree.path(city);
        String country = path.getLast().code();
        if (country == null) {
            return Set.of();
        }
        List<Town> named = directory.named(country, city.nameKey());
        String region = regionOf(path);
        if (region != null && named.stream().noneMatch(town -> region.equals(town.region()))) {
            return Set.of();
        }
        return named.stream()
                .filter(town -> region == null || town.region() == null || region.equals(town.region()))
                .map(Town::id)
                .collect(Collectors.toUnmodifiableSet());
    }

    /** {@code null} when the place stands directly in its country. */
    private static @Nullable String regionOf(List<Place> path) {
        return path.stream()
                .filter(step -> step.kind() == PlaceKind.REGION)
                .map(Place::code)
                .findFirst()
                .orElse(null);
    }
}
