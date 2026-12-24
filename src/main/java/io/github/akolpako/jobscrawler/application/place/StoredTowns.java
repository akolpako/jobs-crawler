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
     * A stored place is the town the directory has of its name in its region. One in no region is the town the
     * directory has of its name in the country, as for {@link PlacePaths}. A city in a region without such a town
     * was put there by the user: it is the only town of the country left with its name, whether the spelling names
     * that town or not, and with several left it may be any of them.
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
        elsewhere.sort(Comparator.comparing(place -> regionOf(place, tree) != null));
        Set<String> doubtful = new HashSet<>();
        for (Place place : elsewhere) {
            Optional<Town> meant = meant(place, byTown.keySet(), tree, directory);
            if (meant.isPresent()) {
                byTown.put(meant.get().id(), place);
            } else {
                towns.stream().filter(town -> named(place, town, tree)).forEach(town -> doubtful.add(town.id()));
            }
        }
        return new StoredTowns(byTown, doubtful);
    }

    /**
     * Which town a city is that the directory does not have in its region; empty when it may be several.
     *
     * @param held the ids of the towns that are other stored places
     */
    private static Optional<Town> meant(Place city, Set<String> held, PlaceTree tree, PlaceDirectory directory) {
        String country = countryOf(city, tree);
        List<Town> known = directory.named(country, city.nameKey());
        if (regionOf(city, tree) == null
                && !known.isEmpty()
                && !held.contains(known.getFirst().id())) {
            return Optional.of(known.getFirst());
        }
        List<Town> left =
                known.stream().filter(town -> !held.contains(town.id())).toList();
        return directory.downloaded(country) && left.size() == 1 ? Optional.of(left.getFirst()) : Optional.empty();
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
