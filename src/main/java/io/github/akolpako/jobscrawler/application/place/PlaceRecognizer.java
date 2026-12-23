package io.github.akolpako.jobscrawler.application.place;

import io.github.akolpako.jobscrawler.application.place.Recognition.Ambiguous;
import io.github.akolpako.jobscrawler.application.place.Recognition.Found;
import io.github.akolpako.jobscrawler.application.place.Recognition.NotFound;
import io.github.akolpako.jobscrawler.application.place.Recognition.Rule;
import io.github.akolpako.jobscrawler.domain.place.Cities;
import io.github.akolpako.jobscrawler.domain.place.CountrySpelling;
import io.github.akolpako.jobscrawler.domain.place.KnownRegion;
import io.github.akolpako.jobscrawler.domain.place.Names;
import io.github.akolpako.jobscrawler.domain.place.PlaceKey;
import io.github.akolpako.jobscrawler.domain.place.Regions;
import io.github.akolpako.jobscrawler.domain.place.Town;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Tells which place of the directory a spelling of a site means. It only answers and stores nothing. A wrong place
 * is worse than a spelling that waits for the agent, so the whole spelling must be the name of the place: it is not
 * taken apart, and the name of a country is no town.
 *
 * <p>A town is chosen only among the built-in cities of the countries of search, never a section of a city, by one
 * of two rules:
 * <ul>
 *   <li>{@link Rule#LARGE_CITY}: it has {@value #LARGE} people or more, and every other town of the name in these
 *       countries at most 1/{@value #TIMES_SMALLER} of them. The towns of the countries need not be downloaded:
 *       towns of the name with fewer than 5000 people, which the built-in cities lack, do not stand in the way of a
 *       large city.
 *   <li>{@link Rule#ONLY_TOWN}: no other town of these countries has the name, which only the downloaded towns of
 *       all of them can tell, and no city abroad of the name is larger.
 * </ul>
 * {@link Rule#REGION}: a region is chosen when it has no city of its own name and no built-in city of these
 * countries has the name. The region a town stands in never competes with it; another region of the name does.
 *
 * <p>A name the directory has but no rule chooses is {@link Ambiguous}, also with one candidate: a village, which
 * may be the namesake of a city abroad, or a section of a city.
 */
final class PlaceRecognizer {

    private static final int LARGE = 100_000;
    private static final int TIMES_SMALLER = 50;

    private final PlaceDirectory directory;

    PlaceRecognizer(PlaceDirectory directory) {
        this.directory = directory;
    }

    /**
     * @param spelling  as the site writes it, not its key
     * @param countries the ISO 3166 codes of the countries of search
     */
    Recognition recognize(String spelling, Set<String> countries) {
        String key = PlaceKey.of(spelling).orElse(null);
        if (key == null || CountrySpelling.fit(key, Set.of(), true) != CountrySpelling.Fit.NAMES_MORE) {
            return new NotFound();
        }
        List<KnownRegion> regions = countries.stream()
                .sorted()
                .flatMap(country -> Regions.of(country).stream())
                .filter(region -> Names.named(region.names(), key))
                .toList();
        List<Town> cities = countries.stream()
                .flatMap(country -> Cities.named(country, key).stream())
                .filter(city -> !Cities.isSection(city))
                .sorted((one, other) -> Long.compare(other.population(), one.population()))
                .toList();
        Named named = new Named(key, countries, cities, regions, Cities.namesakes(key));
        return (cities.isEmpty() ? region(named) : city(cities.getFirst(), named)).orElseGet(() -> undecided(named));
    }

    private Recognition undecided(Named named) {
        Map<String, Town> towns = new LinkedHashMap<>();
        named.cities().forEach(city -> towns.put(city.id(), city));
        named.countries().stream()
                .flatMap(country -> directory.named(country, named.key()).stream())
                .forEach(town -> towns.putIfAbsent(town.id(), town));
        List<DirectoryPlace> candidates = new ArrayList<>();
        towns.values().stream()
                .sorted((one, other) -> Long.compare(other.population(), one.population()))
                .map(PlaceRecognizer::townPlace)
                .forEach(candidates::add);
        named.regions().stream()
                .filter(region ->
                        towns.values().stream().noneMatch(town -> region.code().equals(town.region())))
                .map(DirectoryPlace.OfRegion::new)
                .forEach(candidates::add);
        return candidates.isEmpty() ? new NotFound() : new Ambiguous(candidates);
    }

    private Optional<Recognition> city(Town city, Named named) {
        if (named.regions().stream().anyMatch(region -> !region.code().equals(city.region()))) {
            return Optional.empty();
        }
        List<Town> rivals = named.others(city, true);
        if (city.population() >= LARGE
                && rivals.stream().allMatch(rival -> rival.population() * TIMES_SMALLER <= city.population())) {
            return Optional.of(new Found(townPlace(city), Rule.LARGE_CITY));
        }
        boolean only = rivals.isEmpty()
                && named.others(city, false).stream().noneMatch(abroad -> abroad.population() > city.population())
                && onlyDownloaded(city, named);
        return only ? Optional.of(new Found(townPlace(city), Rule.ONLY_TOWN)) : Optional.empty();
    }

    private boolean onlyDownloaded(Town city, Named named) {
        return named.countries().stream()
                .allMatch(country -> directory.downloaded(country)
                        && directory.named(country, named.key()).stream()
                                .allMatch(town -> town.id().equals(city.id())));
    }

    private static Optional<Recognition> region(Named named) {
        if (named.regions().size() != 1) {
            return Optional.empty();
        }
        KnownRegion region = named.regions().getFirst();
        boolean only = Cities.namesake(region).isEmpty()
                && named.builtIn().stream().noneMatch(city -> named.countries().contains(city.country()));
        return only ? Optional.of(new Found(new DirectoryPlace.OfRegion(region), Rule.REGION)) : Optional.empty();
    }

    private static DirectoryPlace townPlace(Town town) {
        return new DirectoryPlace.OfTown(town, regionOf(town));
    }

    private static @Nullable KnownRegion regionOf(Town town) {
        String code = town.region();
        return code == null ? null : Regions.byCode(code).orElse(null);
    }

    /**
     * What the directory has of one name.
     *
     * @param cities  the towns that may be chosen, larger first
     * @param regions the regions of the countries of search
     * @param builtIn every built-in city of the name, of any country and by its names in any script
     */
    private record Named(
            String key, Set<String> countries, List<Town> cities, List<KnownRegion> regions, List<Town> builtIn) {

        /** The other built-in cities of the name, in the countries of search or abroad. */
        List<Town> others(Town city, boolean inCountries) {
            return builtIn.stream()
                    .filter(other -> !other.id().equals(city.id()))
                    .filter(other -> countries.contains(other.country()) == inCountries)
                    .toList();
        }
    }
}
