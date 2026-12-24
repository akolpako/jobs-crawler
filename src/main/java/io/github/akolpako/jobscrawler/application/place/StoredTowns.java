package io.github.akolpako.jobscrawler.application.place;

import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.place.PlaceKind;
import io.github.akolpako.jobscrawler.domain.place.PlaceTree;
import io.github.akolpako.jobscrawler.domain.place.Town;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Which stored places some towns of one spelling are, also when the user keeps a town under another parent. A path
 * by names would store such a town a second time.
 *
 * @param byTown   the stored places by the ids of their towns
 * @param doubtful the ids of the towns a stored city may be, when nothing tells which of them it is
 */
record StoredTowns(Map<String, Place> byTown, Set<String> doubtful) {

    StoredTowns {
        byTown = Map.copyOf(byTown);
        doubtful = Set.copyOf(doubtful);
    }

    /**
     * A stored place is the town the directory has of its name in its region. A city it does not have there was
     * put there by the user: it is the only town left with its name, and with several left it may be any of them.
     * One in no region is the town the directory has of its name in the country, as for {@link PlacePaths}.
     *
     * @param towns larger first
     */
    static StoredTowns of(List<Town> towns, PlaceTree tree, PlaceDirectory directory) {
        List<Place> namesakes = tree.places().stream()
                .filter(place -> place.kind() == PlaceKind.CITY || place.kind() == PlaceKind.DISTRICT)
                .filter(place -> towns.stream().anyMatch(town -> named(place, town, tree)))
                .sorted(Comparator.comparing(Place::kind))
                .toList();
        Map<String, Place> byTown = new LinkedHashMap<>();
        List<Place> elsewhere = new ArrayList<>();
        for (Place place : namesakes) {
            Optional<Town> there = inItsRegion(place, tree, directory);
            if (there.isPresent()) {
                byTown.putIfAbsent(there.get().id(), place);
            } else if (place.kind() == PlaceKind.CITY) {
                elsewhere.add(place);
            }
        }
        Set<String> doubtful = new HashSet<>();
        for (Place place : elsewhere) {
            List<Town> left = towns.stream()
                    .filter(town -> !byTown.containsKey(town.id()) && named(place, town, tree))
                    .toList();
            Optional<Town> meant = meant(place, left, tree, directory);
            if (meant.isPresent()) {
                byTown.put(meant.get().id(), place);
            } else {
                left.forEach(town -> doubtful.add(town.id()));
            }
        }
        return new StoredTowns(byTown, doubtful);
    }

    /** Which of the towns left a city is that the directory does not have in its region; empty when it may be several. */
    private static Optional<Town> meant(Place city, List<Town> left, PlaceTree tree, PlaceDirectory directory) {
        String country = countryOf(city, tree);
        if (regionOf(city, tree) == null) {
            Optional<Town> known = directory.town(country, null, city.nameKey()).filter(left::contains);
            if (known.isPresent()) {
                return known;
            }
        } else if (!directory.downloaded(country)) {
            return Optional.empty();
        }
        return left.size() == 1 ? Optional.of(left.getFirst()) : Optional.empty();
    }

    /** The stored place the town is. */
    Optional<Place> placeOf(Town town) {
        return Optional.ofNullable(byTown.get(town.id()));
    }

    /** Whether the town is not known to be stored, but a stored city of its name may be it. */
    boolean mayHold(Town town) {
        return !byTown.containsKey(town.id()) && doubtful.contains(town.id());
    }

    private static boolean named(Place place, Town town, PlaceTree tree) {
        return town.keys().contains(place.nameKey()) && town.country().equals(countryOf(place, tree));
    }

    /** The town the directory has of the place's name in the region the place stands in. */
    private static Optional<Town> inItsRegion(Place place, PlaceTree tree, PlaceDirectory directory) {
        String region = regionOf(place, tree);
        return region == null ? Optional.empty() : directory.town(countryOf(place, tree), region, place.nameKey());
    }

    private static @Nullable String regionOf(Place place, PlaceTree tree) {
        return tree.path(place).stream()
                .filter(step -> step.kind() == PlaceKind.REGION)
                .findFirst()
                .map(Place::code)
                .orElse(null);
    }

    private static String countryOf(Place place, PlaceTree tree) {
        return Optional.ofNullable(tree.path(place).getLast().code()).orElse("");
    }
}
