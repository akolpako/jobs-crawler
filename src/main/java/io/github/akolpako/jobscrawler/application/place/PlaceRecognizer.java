package io.github.akolpako.jobscrawler.application.place;

import io.github.akolpako.jobscrawler.application.place.Recognition.Ambiguous;
import io.github.akolpako.jobscrawler.application.place.Recognition.Found;
import io.github.akolpako.jobscrawler.application.place.Recognition.NotFound;
import io.github.akolpako.jobscrawler.application.place.Recognition.Rule;
import io.github.akolpako.jobscrawler.domain.place.Cities;
import io.github.akolpako.jobscrawler.domain.place.CountryNames;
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
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * Tells which place of the directory a spelling of a site means. It only answers and stores nothing. A wrong place
 * is worse than a spelling that waits for the agent, so the whole spelling must be the name of the place, or a town
 * followed by its region, its country or both; the name of a country is no town.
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
 * <p>Three forms name more than the town, and nothing else is taken apart. Parts without text do not count.
 * <ul>
 *   <li>{@code Baden, Switzerland}, {@link Rule#NAMED_COUNTRY}: the rules above within that country alone, whatever
 *       cities abroad have the name. {@code Basel, Basel, Switzerland} reads the same when the repeated name is no
 *       region.
 *   <li>{@code Buchs, Aargau, Switzerland} and {@code Buchs (Aargau)}, {@link Rule#NAMED_REGION}: the built-in city
 *       of that region, when every other one of the name there has at most 1/{@value #TIMES_SMALLER} of its people.
 *       The towns need not be downloaded. The region must be named exactly, in brackets by a name of only one region
 *       of the countries of search.
 * </ul>
 * A named country that is not a country of search gives no place, and neither does another town between the town and
 * the country. A name in brackets that a country has too, as Georgia, is read as the country and gives none.
 *
 * <p>One mistake is known and accepted: {@code Winterthur, Zurich, Switzerland} is read as a town and its region,
 * also when the site means two cities.
 *
 * <p>A name the directory has but no rule chooses is {@link Ambiguous}, also with one candidate: a village, which
 * may be the namesake of a city abroad, or a section of a city.
 */
final class PlaceRecognizer {

    private static final int LARGE = 100_000;
    private static final int TIMES_SMALLER = 50;
    private static final Pattern SEPARATOR = Pattern.compile("[,;]");
    private static final Pattern IN_BRACKETS = Pattern.compile("([^,;()]+)\\(([^,;()]+)\\)\\s*");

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
        List<String> parts = SEPARATOR
                .splitAsStream(spelling)
                .filter(part -> !part.isBlank())
                .toList();
        String country = CountryNames.codeOf(parts.getLast()).orElse(null);
        if (country != null) {
            return countries.contains(country) && spelling.indexOf(';') < 0
                    ? beforeCountry(parts.subList(0, parts.size() - 1), country)
                    : new NotFound();
        }
        Matcher brackets = IN_BRACKETS.matcher(spelling);
        if (brackets.matches()) {
            if (CountryNames.codeOf(brackets.group(2)).isPresent()) {
                return new NotFound();
            }
            List<KnownRegion> regions = regionsNamed(brackets.group(2), countries);
            if (regions.size() == 1) {
                return inRegion(brackets.group(1), regions.getFirst());
            }
        }
        return byName(key, countries, false);
    }

    /** @param parts what stands before the name of the country */
    private Recognition beforeCountry(List<String> parts, String country) {
        String town = PlaceKey.of(parts.getFirst()).orElse(null);
        if (town == null || parts.size() > 2) {
            return new NotFound();
        }
        if (parts.size() == 2) {
            List<KnownRegion> regions = regionsNamed(parts.getLast(), Set.of(country));
            if (regions.size() == 1) {
                return inRegion(parts.getFirst(), regions.getFirst());
            }
            boolean repeated = PlaceKey.of(parts.getLast()).filter(town::equals).isPresent();
            if (!regions.isEmpty() || !repeated) {
                return new NotFound();
            }
        }
        Recognition answer = byName(town, Set.of(country), true);
        return answer instanceof Found found ? new Found(found.place(), Rule.NAMED_COUNTRY) : answer;
    }

    private Recognition inRegion(String town, KnownRegion region) {
        String key = PlaceKey.of(town).orElse(null);
        if (key == null) {
            return new NotFound();
        }
        List<Town> cities = Cities.named(region.country(), key).stream()
                .filter(city -> mayStandIn(region, city))
                .toList();
        Optional<Town> largest = cities.stream()
                .filter(city -> region.code().equals(city.region()) && !Cities.isSection(city))
                .findFirst();
        if (largest.isPresent()
                && cities.stream()
                        .filter(other -> !other.id().equals(largest.get().id()))
                        .allMatch(other -> muchSmaller(other, largest.get()))) {
            return new Found(townPlace(largest.get()), Rule.NAMED_REGION);
        }
        List<Town> known = directory.named(region.country(), key).stream()
                .filter(any -> mayStandIn(region, any))
                .toList();
        return undecided(Stream.concat(cities.stream(), known.stream()).toList(), List.of());
    }

    /** A town whose region the directory does not know may stand in any. */
    private static boolean mayStandIn(KnownRegion region, Town town) {
        return town.region() == null || region.code().equals(town.region());
    }

    private static List<KnownRegion> regionsNamed(String name, Set<String> countries) {
        String key = PlaceKey.of(name).orElse("");
        return countries.stream()
                .sorted()
                .flatMap(country -> Regions.of(country).stream())
                .filter(region -> Names.named(region.names(), key))
                .toList();
    }

    /** @param countryNamed whether the spelling names the country, so that cities abroad do not matter */
    private Recognition byName(String key, Set<String> countries, boolean countryNamed) {
        List<Town> cities = countries.stream()
                .flatMap(country -> Cities.named(country, key).stream())
                .filter(city -> !Cities.isSection(city))
                .sorted((one, other) -> Long.compare(other.population(), one.population()))
                .toList();
        Named named =
                new Named(key, countries, countryNamed, cities, regionsNamed(key, countries), Cities.namesakes(key));
        return (cities.isEmpty() ? region(named) : city(cities.getFirst(), named)).orElseGet(() -> undecided(named));
    }

    private Recognition undecided(Named named) {
        Stream<Town> known =
                named.countries().stream().flatMap(country -> directory.named(country, named.key()).stream());
        return undecided(Stream.concat(named.cities().stream(), known).toList(), named.regions());
    }

    /** @param towns may have a town twice; the first is taken */
    private static Recognition undecided(List<Town> towns, List<KnownRegion> regions) {
        Map<String, Town> byId = new LinkedHashMap<>();
        towns.forEach(town -> byId.putIfAbsent(town.id(), town));
        List<DirectoryPlace> candidates = new ArrayList<>();
        byId.values().stream()
                .sorted((one, other) -> Long.compare(other.population(), one.population()))
                .map(PlaceRecognizer::townPlace)
                .forEach(candidates::add);
        regions.stream()
                .filter(region -> towns.stream().noneMatch(town -> region.code().equals(town.region())))
                .map(DirectoryPlace.OfRegion::new)
                .forEach(candidates::add);
        return candidates.isEmpty() ? new NotFound() : new Ambiguous(candidates);
    }

    private Optional<Recognition> city(Town city, Named named) {
        if (named.regions().stream().anyMatch(region -> !region.code().equals(city.region()))) {
            return Optional.empty();
        }
        List<Town> rivals = named.others(city, true);
        if (city.population() >= LARGE && rivals.stream().allMatch(rival -> muchSmaller(rival, city))) {
            return Optional.of(new Found(townPlace(city), Rule.LARGE_CITY));
        }
        boolean only = rivals.isEmpty()
                && (named.countryNamed()
                        || named.others(city, false).stream()
                                .noneMatch(abroad -> abroad.population() > city.population()))
                && onlyDownloaded(city, named);
        return only ? Optional.of(new Found(townPlace(city), Rule.ONLY_TOWN)) : Optional.empty();
    }

    private static boolean muchSmaller(Town rival, Town city) {
        return rival.population() * TIMES_SMALLER <= city.population();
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
     * @param countries    the countries of search, or the one the spelling names
     * @param countryNamed whether the spelling names the country
     * @param cities       the towns that may be chosen, larger first
     * @param regions      the regions of these countries
     * @param builtIn      every built-in city of the name, of any country and by its names in any script
     */
    private record Named(
            String key,
            Set<String> countries,
            boolean countryNamed,
            List<Town> cities,
            List<KnownRegion> regions,
            List<Town> builtIn) {

        /** The other built-in cities of the name, in these countries or abroad. */
        List<Town> others(Town city, boolean inCountries) {
            return builtIn.stream()
                    .filter(other -> !other.id().equals(city.id()))
                    .filter(other -> countries.contains(other.country()) == inCountries)
                    .toList();
        }
    }
}
