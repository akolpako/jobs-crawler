package io.github.akolpako.jobscrawler.application.place;

import io.github.akolpako.jobscrawler.application.port.out.place.DuplicatePlaceException;
import io.github.akolpako.jobscrawler.application.port.out.place.PlaceRepository;
import io.github.akolpako.jobscrawler.application.shared.OptimisticRetry;
import io.github.akolpako.jobscrawler.domain.place.AliasState.AliasKind;
import io.github.akolpako.jobscrawler.domain.place.Cities;
import io.github.akolpako.jobscrawler.domain.place.KnownRegion;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.place.PlaceKey;
import io.github.akolpako.jobscrawler.domain.place.PlaceKind;
import io.github.akolpako.jobscrawler.domain.place.PlaceRefusal;
import io.github.akolpako.jobscrawler.domain.place.PlaceStep;
import io.github.akolpako.jobscrawler.domain.place.PlaceTree;
import io.github.akolpako.jobscrawler.domain.place.Regions;
import io.github.akolpako.jobscrawler.domain.place.Town;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Turns paths into stored places: finds the places a path names and makes only the missing ones. A region is known
 * by its code, which must be one the server knows; a city also by any of its names the server knows ({@code Genève}
 * finds the stored {@code Geneva}). A new region or city takes its name from what the server knows; a new region
 * with a city of its name comes with that city, or takes in the city of its name that stood in the country, keeping
 * its id, spellings and vacancies. A city named like a region of its country is the region's city, made there when
 * missing, never a second one beside the region. A new place like a stored one of its kind in its country is made,
 * marked as possibly the same; the user merges them. A city new in a region of its name takes over the region's
 * spellings: the region and the city of its name are one place. The first new place of a country starts the
 * download of its towns.
 */
final class PlacePaths {

    private static final Logger log = LoggerFactory.getLogger(PlacePaths.class);

    private final PlaceRepository places;
    private final SpellingMarks marks;
    private final TownFileService towns;
    private final Clock clock;

    PlacePaths(PlaceRepository places, SpellingMarks marks, TownFileService towns, Clock clock) {
        this.places = places;
        this.marks = marks;
        this.towns = towns;
        this.clock = clock;
    }

    /**
     * The ids of the places of the paths, in order, each once.
     *
     * @throws InvalidValueException when a path is wrong; a region the server does not know is refused before
     *                               anything is stored
     */
    List<String> placesOf(List<List<PlaceStep>> paths, Actor by) {
        paths.forEach(PlacePaths::requireKnownRegions);
        Walk walk = start(by);
        List<String> ids =
                paths.stream().map(path -> placeOf(path, walk)).distinct().toList();
        walk.countries().forEach(towns::requestIfDue);
        return ids;
    }

    /**
     * The id of the place of each path, by the keys of {@code paths}. A path the stored places refuse, because the
     * user arranged them in another way, is left out.
     */
    Map<String, String> placesByKey(Map<String, List<PlaceStep>> paths, Actor by) {
        Walk walk = start(by);
        Map<String, String> ids = new LinkedHashMap<>();
        paths.forEach((key, path) -> {
            try {
                ids.put(key, placeOf(path, walk));
            } catch (InvalidValueException e) {
                log.info("The path of spelling {} does not fit the stored places: {}", key, e.getMessage());
            }
        });
        walk.countries().forEach(towns::requestIfDue);
        return ids;
    }

    private Walk start(Actor by) {
        PlaceTree tree = new PlaceTree(places.findAll(), places.findAliasesByKind(Set.of(AliasKind.RESOLVED)));
        return new Walk(tree, new PlaceDirectory(towns.repository()), by, new LinkedHashSet<>());
    }

    private String placeOf(List<PlaceStep> path, Walk walk) {
        return Objects.requireNonNull(walk.tree().settled(walk(path, walk)).id(), "a stored place has an id");
    }

    private static void requireKnownRegions(List<PlaceStep> path) {
        path.stream()
                .filter(step -> step.kind() == PlaceKind.REGION)
                .forEach(step -> Place.requireKnownRegion(step.code()));
    }

    private Place walk(List<PlaceStep> path, Walk walk) {
        Place current = null;
        for (PlaceStep step : path) {
            current = step(step, current, walk);
        }
        return Objects.requireNonNull(current, "a path has a step");
    }

    private Place step(PlaceStep step, @Nullable Place parent, Walk walk) {
        PlaceTree tree = walk.tree();
        String id = step.id();
        if (id != null) {
            Place known =
                    tree.byId(id).orElseThrow(() -> new InvalidValueException(PlaceRefusal.UNKNOWN_PLACE.with(id)));
            if (parent != null) {
                requireIn(known, parent);
            }
            return known;
        }
        PlaceKind kind = Objects.requireNonNull(step.kind(), "a step without an id has a kind");
        if (kind == PlaceKind.COUNTRY) {
            if (parent != null) {
                throw new InvalidValueException(PlaceRefusal.COUNTRY_STARTS.with());
            }
            String code = Objects.requireNonNull(step.code(), "a country step has a code");
            return tree.countryByCode(code)
                    .orElseGet(() -> create(Place.country(code, walk.by(), clock.instant()), walk));
        }
        if (parent == null) {
            throw new InvalidValueException(PlaceRefusal.PATH_START.with(PlaceRefusal.kind(kind)));
        }
        String name = Objects.requireNonNull(step.name(), "a step below a country has a name");
        Place found = tree.find(kind, step.code(), name, parent).orElse(null);
        if (found != null) {
            requireIn(found, parent);
            return found;
        }
        return switch (kind) {
            case REGION -> region(Objects.requireNonNull(step.code(), "a region step has a code"), parent, walk);
            case CITY -> city(name, parent, walk);
            case COUNTRY, DISTRICT -> create(Place.under(parent, step, walk.by(), clock.instant()), walk);
        };
    }

    /**
     * A new region, named as the server knows it, with the city of its name: the one standing in the country, or a
     * new one when the server knows it.
     */
    private Place region(String code, Place country, Walk walk) {
        KnownRegion known =
                Regions.byCode(code).orElseThrow(() -> new InvalidValueException(PlaceRefusal.NO_REGION.with(code)));
        Place region = create(
                Place.under(country, PlaceStep.region(code, PlaceDirectory.nameOf(known)), walk.by(), clock.instant()),
                walk);
        PlaceTree tree = walk.tree();
        Optional<Place> loose = tree.find(PlaceKind.CITY, null, region.name(), country)
                .filter(city -> city.nameKey().equals(region.nameKey()));
        if (loose.isPresent() && tree.cityNamedLike(region).isEmpty() && movedInto(loose.get(), region, walk)) {
            return region;
        }
        Cities.namesake(known)
                .filter(city -> walk.tree()
                        .find(PlaceKind.CITY, null, city.name(), region)
                        .isEmpty())
                .ifPresent(city ->
                        create(Place.under(region, PlaceStep.city(city.name()), walk.by(), clock.instant()), walk));
        return region;
    }

    /**
     * A city by any of its names the server knows, stored under {@code parent} already or new under the name the
     * server gives it; a city the server does not know keeps the name given. A city of a country named like a region
     * of it is looked for, and made, in that region.
     */
    private Place city(String name, Place parent, Walk walk) {
        PlaceTree tree = walk.tree();
        String country = Objects.requireNonNull(tree.path(parent).getLast().code(), "a country has a code");
        String region = parent.kind() == PlaceKind.REGION ? parent.code() : null;
        Optional<Town> town = PlaceKey.of(name).flatMap(key -> walk.directory().town(country, region, key));
        List<String> names = town.map(Town::names).orElseGet(() -> List.of(name));
        Optional<Place> namedRegion = parent.kind() == PlaceKind.COUNTRY
                ? firstNamed(PlaceKind.REGION, names, parent, tree)
                : Optional.empty();
        if (namedRegion.isPresent()) {
            Place inRegion = namedRegion.get();
            return tree.find(PlaceKind.CITY, null, name, inRegion).orElseGet(() -> city(name, inRegion, walk));
        }
        if (town.isEmpty()) {
            return create(Place.under(parent, PlaceStep.city(name), walk.by(), clock.instant()), walk);
        }
        Optional<Place> stored = firstNamed(PlaceKind.CITY, names, parent, tree);
        if (stored.isPresent()) {
            return stored.get();
        }
        return create(Place.under(parent, PlaceStep.city(town.get().name()), walk.by(), clock.instant()), walk);
    }

    private static Optional<Place> firstNamed(PlaceKind kind, List<String> names, Place parent, PlaceTree tree) {
        return names.stream()
                .flatMap(other -> tree.find(kind, null, other, parent).stream())
                .findFirst();
    }

    /**
     * Moves the city of a new region's name from the country into the region, read again so a change meanwhile is
     * not lost.
     *
     * @return whether it moved; not when it was removed or moved elsewhere meanwhile
     */
    private boolean movedInto(Place city, Place region, Walk walk) {
        String id = Objects.requireNonNull(city.id(), "a stored place has an id");
        Optional<Place> moved = OptimisticRetry.call(() -> places.findById(id)
                .filter(stored -> Objects.equals(stored.parentId(), region.parentId()))
                .map(stored -> places.update(stored.edited(null, region))));
        moved.ifPresent(stored -> {
            walk.tree().add(stored);
            takeOverRegion(stored, walk.tree());
        });
        return moved.isPresent();
    }

    private Place create(Place candidate, Walk walk) {
        PlaceTree tree = walk.tree();
        Place stored;
        try {
            stored = places.insert(candidate.likely(
                    likelyDuplicate(candidate, walk).map(Place::id).orElse(null)));
        } catch (DuplicatePlaceException e) {
            stored = places.findSame(candidate).orElseThrow(() -> e);
        }
        tree.add(stored);
        takeOverRegion(stored, tree);
        Optional.ofNullable(tree.path(stored).getLast().code()).ifPresent(walk.countries()::add);
        return stored;
    }

    /**
     * The stored place {@code candidate} may be the same as. Of a place the server makes it knows what it is, so
     * another town or region of the directory with a similar name ({@code Omsk} and {@code Tomsk}) is none.
     */
    private static Optional<Place> likelyDuplicate(Place candidate, Walk walk) {
        PlaceTree tree = walk.tree();
        if (candidate.by() != Actor.SYSTEM) {
            return tree.similarTo(candidate);
        }
        if (candidate.kind() == PlaceKind.REGION) {
            return Optional.empty();
        }
        Optional<String> own = townId(candidate, walk);
        return tree.similarTo(candidate, stored -> {
            Optional<String> other = townId(stored, walk);
            return own.isEmpty() || other.isEmpty() || own.equals(other);
        });
    }

    /** The id of the directory's town a city stands for; empty when the directory does not have it. */
    private static Optional<String> townId(Place city, Walk walk) {
        List<Place> path = walk.tree().path(city);
        String country = path.getLast().code();
        String region = path.size() > 1 && path.get(1).kind() == PlaceKind.REGION
                ? path.get(1).code()
                : null;
        return country == null
                ? Optional.empty()
                : walk.directory().town(country, region, city.nameKey()).map(Town::id);
    }

    private void takeOverRegion(Place city, PlaceTree tree) {
        String parentId = city.parentId();
        if (city.kind() != PlaceKind.CITY || parentId == null) {
            return;
        }
        tree.byId(parentId)
                .filter(parent ->
                        parent.kind() == PlaceKind.REGION && parent.nameKey().equals(city.nameKey()))
                .ifPresent(region ->
                        marks.replacePlace(Objects.requireNonNull(region.id()), Objects.requireNonNull(city.id())));
    }

    /**
     * One call's walk through its paths.
     *
     * @param countries the countries a new place was stored in
     */
    private record Walk(PlaceTree tree, PlaceDirectory directory, Actor by, Set<String> countries) {}

    private static void requireIn(Place place, Place parent) {
        if (!Objects.equals(place.parentId(), parent.id())) {
            throw new InvalidValueException(PlaceRefusal.NOT_IN.with(place.name(), parent.name()));
        }
    }
}
