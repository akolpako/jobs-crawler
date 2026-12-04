package io.github.akolpako.jobscrawler.application.place;

import io.github.akolpako.jobscrawler.application.port.in.place.FoundPlace;
import io.github.akolpako.jobscrawler.application.port.in.place.KnownMatch;
import io.github.akolpako.jobscrawler.application.port.in.place.PlaceSearch;
import io.github.akolpako.jobscrawler.application.port.in.place.SearchPlacesUseCase;
import io.github.akolpako.jobscrawler.application.port.out.place.PlaceRepository;
import io.github.akolpako.jobscrawler.application.port.out.place.TownRepository;
import io.github.akolpako.jobscrawler.domain.place.Cities;
import io.github.akolpako.jobscrawler.domain.place.CountryNames;
import io.github.akolpako.jobscrawler.domain.place.KnownRegion;
import io.github.akolpako.jobscrawler.domain.place.Names;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.place.PlaceKey;
import io.github.akolpako.jobscrawler.domain.place.PlaceKind;
import io.github.akolpako.jobscrawler.domain.place.PlaceRefusal;
import io.github.akolpako.jobscrawler.domain.place.PlaceTree;
import io.github.akolpako.jobscrawler.domain.place.Regions;
import io.github.akolpako.jobscrawler.domain.place.Town;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Finds places by the beginning of any of their names: the stored ones, and the countries, regions and cities the
 * server knows beyond them, each with the path that stores it.
 */
public final class PlaceSearchService implements SearchPlacesUseCase {

    private final PlaceRepository places;
    private final TownRepository towns;

    public PlaceSearchService(PlaceRepository places, TownRepository towns) {
        this.places = places;
        this.towns = towns;
    }

    @Override
    public PlaceSearch search(String text, Set<PlaceKind> kinds) {
        String prefix =
                PlaceKey.of(text).orElseThrow(() -> new InvalidValueException(PlaceRefusal.EMPTY_SEARCH.with()));
        Set<PlaceKind> asked = kinds.isEmpty() ? Set.of(PlaceKind.values()) : Set.copyOf(kinds);
        PlaceTree tree = new PlaceTree(places.findAll(), List.of());
        PlaceDirectory.Found towns = new PlaceDirectory(this.towns).startingWith(prefix);
        SearchFound found = new SearchFound(tree, prefix, asked);
        if (asked.contains(PlaceKind.COUNTRY)) {
            CountryNames.startingWith(prefix).forEach(found::country);
        }
        if (asked.contains(PlaceKind.REGION) || asked.contains(PlaceKind.CITY)) {
            Regions.startingWith(prefix).forEach(found::region);
        }
        if (asked.contains(PlaceKind.CITY)) {
            towns.towns().forEach(found::town);
        }
        List<FoundPlace> ordered = found.ordered();
        int shown = Math.min(MOST, ordered.size());
        long more = ordered.size() - shown + towns.beyond();
        return new PlaceSearch(known(tree, prefix, asked, towns.towns()), ordered.subList(0, shown), (int)
                Math.min(Integer.MAX_VALUE, more));
    }

    /** The stored places named by the prefix: by their own name, or by another name the server knows for them. */
    private static List<KnownMatch> known(PlaceTree tree, String prefix, Set<PlaceKind> kinds, List<Town> found) {
        Map<String, String> countries = CountryNames.startingWith(prefix);
        List<KnownMatch> known = new ArrayList<>();
        for (Place place : tree.places()) {
            if (!kinds.contains(place.kind())) {
                continue;
            }
            if (place.nameKey().startsWith(prefix)) {
                known.add(new KnownMatch(place, null));
                continue;
            }
            otherName(place, tree, prefix, countries, found)
                    .ifPresent(matched -> known.add(new KnownMatch(place, matched)));
        }
        known.sort(Comparator.comparing((KnownMatch match) -> match.place().name(), String.CASE_INSENSITIVE_ORDER));
        return known;
    }

    private static Optional<String> otherName(
            Place place, PlaceTree tree, String prefix, Map<String, String> countries, List<Town> found) {
        String code = place.code();
        return switch (place.kind()) {
            case COUNTRY -> Optional.ofNullable(code == null ? null : countries.get(code));
            case REGION ->
                Optional.ofNullable(code)
                        .flatMap(Regions::byCode)
                        .flatMap(region -> Names.startingWith(region.names(), prefix));
            case CITY -> cityName(place, tree, prefix, found);
            case DISTRICT -> Optional.empty();
        };
    }

    /** Another name of a stored city: of the town it is, or of the region of its name. */
    private static Optional<String> cityName(Place city, PlaceTree tree, String prefix, List<Town> found) {
        String country = tree.path(city).getLast().code();
        Optional<String> ofTown = found.stream()
                .filter(town -> town.country().equals(country) && town.keys().contains(city.nameKey()))
                .findFirst()
                .flatMap(town -> Names.startingWith(town.otherNames(), prefix));
        if (ofTown.isPresent()) {
            return ofTown;
        }
        return Optional.ofNullable(city.parentId())
                .flatMap(tree::byId)
                .filter(parent ->
                        parent.kind() == PlaceKind.REGION && parent.nameKey().equals(city.nameKey()))
                .map(Place::code)
                .flatMap(Regions::byCode)
                .flatMap(region -> Names.startingWith(region.names(), prefix));
    }

    /** What the server knows beyond the stored places, gathered for one search. */
    private static final class SearchFound {

        private final PlaceTree tree;
        private final String prefix;
        private final boolean regions;
        private final boolean cities;
        private final Map<String, Candidate> byKey = new LinkedHashMap<>();

        SearchFound(PlaceTree tree, String prefix, Set<PlaceKind> kinds) {
            this.tree = tree;
            this.prefix = prefix;
            this.regions = kinds.contains(PlaceKind.REGION);
            this.cities = kinds.contains(PlaceKind.CITY);
        }

        void country(String code, String matched) {
            if (tree.countryByCode(code).isPresent()) {
                return;
            }
            String name = Place.countryName(code);
            add(
                    "country:" + code,
                    new Candidate(
                            0,
                            matched,
                            true,
                            0,
                            new FoundPlace(
                                    PlaceKind.COUNTRY,
                                    false,
                                    name,
                                    code,
                                    otherThan(name, matched),
                                    null,
                                    code,
                                    FoundPaths.country(code),
                                    List.of())));
        }

        void region(KnownRegion region) {
            if (tree.byCode(PlaceKind.REGION, region.code()).isPresent()) {
                return;
            }
            Optional<Town> city = Cities.namesake(region);
            String matched = Names.startingWith(region.names(), prefix).orElse(region.name());
            if (regions && cities && city.isPresent()) {
                withCity(region, city.get(), matched);
                return;
            }
            if (!regions) {
                return;
            }
            String name = PlaceDirectory.nameOf(region);
            add(
                    "region:" + region.code(),
                    new Candidate(
                            1,
                            matched,
                            stored(region.country()),
                            0,
                            new FoundPlace(
                                    PlaceKind.REGION,
                                    false,
                                    name,
                                    region.code(),
                                    otherThan(name, matched),
                                    null,
                                    region.country(),
                                    FoundPaths.region(region, name),
                                    FoundPaths.adds(tree, region.country(), null))));
        }

        void town(Town town) {
            Optional<KnownRegion> region = Optional.ofNullable(town.region()).flatMap(Regions::byCode);
            String matched = Names.startingWith(town.names(), prefix).orElse(town.name());
            boolean namesake = region.flatMap(Cities::namesake)
                    .map(Town::id)
                    .filter(town.id()::equals)
                    .isPresent();
            if (namesake
                    && regions
                    && tree.byCode(PlaceKind.REGION, region.get().code()).isEmpty()) {
                withCity(region.get(), town, matched);
                return;
            }
            if (storedCity(town, region.orElse(null))) {
                return;
            }
            Optional<Place> storedRegion = region.flatMap(known -> tree.byCode(PlaceKind.REGION, known.code()));
            String regionName = storedRegion
                    .map(Place::name)
                    .orElseGet(() -> region.map(PlaceDirectory::nameOf).orElse(null));
            add(
                    "town:" + town.id(),
                    new Candidate(
                            2,
                            matched,
                            stored(town.country()),
                            town.population(),
                            new FoundPlace(
                                    PlaceKind.CITY,
                                    false,
                                    town.name(),
                                    null,
                                    otherThan(town.name(), matched),
                                    regionName,
                                    town.country(),
                                    FoundPaths.city(town, region.orElse(null)),
                                    FoundPaths.adds(tree, town.country(), region.orElse(null)))));
        }

        private void withCity(KnownRegion region, Town city, String matched) {
            String name = city.name();
            add(
                    "region:" + region.code(),
                    new Candidate(
                            1,
                            matched,
                            stored(region.country()),
                            city.population(),
                            new FoundPlace(
                                    PlaceKind.CITY,
                                    true,
                                    name,
                                    region.code(),
                                    otherThan(name, matched),
                                    null,
                                    region.country(),
                                    FoundPaths.city(city, region),
                                    FoundPaths.adds(tree, region.country(), null))));
        }

        /** Whether a stored city of the town's country is named like it, in its region or in the country. */
        private boolean storedCity(Town town, @Nullable KnownRegion region) {
            List<String> keys = town.keys();
            return tree.places().stream()
                    .filter(place -> place.kind() == PlaceKind.CITY && keys.contains(place.nameKey()))
                    .anyMatch(place -> {
                        List<Place> path = tree.path(place);
                        return town.country().equals(path.getLast().code())
                                && (region == null
                                        || path.stream().noneMatch(up -> up.kind() == PlaceKind.REGION)
                                        || path.stream()
                                                .anyMatch(up -> region.code().equals(up.code())));
                    });
        }

        private boolean stored(String country) {
            return tree.countryByCode(country).isPresent();
        }

        private void add(String key, Candidate candidate) {
            byKey.merge(key, candidate, (one, other) -> one.exact(prefix) ? one : other);
        }

        List<FoundPlace> ordered() {
            return byKey.values().stream()
                    .sorted(Comparator.comparing((Candidate candidate) -> !candidate.exact(prefix))
                            .thenComparingInt(Candidate::rank)
                            .thenComparing(candidate -> !candidate.ofStoredCountry())
                            .thenComparing(Comparator.comparingLong(Candidate::population)
                                    .reversed())
                            .thenComparing(candidate -> candidate.found().name(), String.CASE_INSENSITIVE_ORDER))
                    .map(Candidate::found)
                    .toList();
        }

        private static @Nullable String otherThan(String name, String matched) {
            return Objects.equals(PlaceKey.of(name), PlaceKey.of(matched)) ? null : matched;
        }
    }

    /**
     * A place the server knows, with what orders it.
     *
     * @param rank    countries, then regions, then cities
     * @param matched the name the prefix matched
     */
    private record Candidate(int rank, String matched, boolean ofStoredCountry, long population, FoundPlace found) {

        boolean exact(String prefix) {
            return PlaceKey.of(matched).filter(prefix::equals).isPresent();
        }
    }
}
