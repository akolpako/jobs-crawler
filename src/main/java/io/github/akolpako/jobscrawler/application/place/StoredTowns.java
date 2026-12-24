package io.github.akolpako.jobscrawler.application.place;

import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.place.PlaceKey;
import io.github.akolpako.jobscrawler.domain.place.PlaceKind;
import io.github.akolpako.jobscrawler.domain.place.PlaceTree;
import io.github.akolpako.jobscrawler.domain.place.Town;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Which stored places some towns of one spelling are, also when the user keeps a town under another parent. A path
 * by names would store such a town a second time.
 *
 * @param byTown  the stored places by the ids of their towns
 * @param unclear stored cities of the towns' names that may be one of them or a village the directory does not have
 */
record StoredTowns(Map<String, Place> byTown, List<Place> unclear) {

    StoredTowns {
        byTown = Map.copyOf(byTown);
        unclear = List.copyOf(unclear);
    }

    /**
     * A stored place is the town the directory has of its name in its region. A city it does not have there, or one
     * that stands in no region, was put there by the user: it is the first of the towns left with its name.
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
        List<Place> unclear = new ArrayList<>();
        for (Place place : elsewhere) {
            if (regionOf(place, tree) != null && !directory.downloaded(countryOf(place, tree))) {
                unclear.add(place);
                continue;
            }
            towns.stream()
                    .filter(town -> !byTown.containsKey(town.id()) && named(place, town, tree))
                    .min(Comparator.comparing(town -> !PlaceKey.of(town.name())
                            .filter(place.nameKey()::equals)
                            .isPresent()))
                    .ifPresent(town -> byTown.put(town.id(), place));
        }
        return new StoredTowns(byTown, unclear);
    }

    /** The stored place the town is. */
    Optional<Place> placeOf(Town town) {
        return Optional.ofNullable(byTown.get(town.id()));
    }

    /** Whether the town is not known to be stored, but a stored city of its name may be it. */
    boolean mayHold(Town town) {
        return !byTown.containsKey(town.id())
                && unclear.stream().anyMatch(place -> town.keys().contains(place.nameKey()));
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
