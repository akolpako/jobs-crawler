package io.github.akolpako.jobscrawler.application.place;

import io.github.akolpako.jobscrawler.application.port.in.place.SpellingTask;
import io.github.akolpako.jobscrawler.application.port.out.config.SourceConfigRepository;
import io.github.akolpako.jobscrawler.application.port.out.place.PlaceRepository;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.place.AliasState.AliasKind;
import io.github.akolpako.jobscrawler.domain.place.CountryNames;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.place.PlaceAlias;
import io.github.akolpako.jobscrawler.domain.place.PlaceKey;
import io.github.akolpako.jobscrawler.domain.place.PlaceKind;
import io.github.akolpako.jobscrawler.domain.place.PlaceTree;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The stored places the agent looks among before it makes a new one: those of the countries the spellings name at
 * their end ({@code Rüti, Zurich, Switzerland}), and of the countries of the sources' locations when a spelling names
 * none: of the place a location is linked to, or else the country its query names. Every
 * stored place when this leads to no stored country. The countries themselves are left out: a country is answered by
 * its code, and an agent given its id takes it for a town in it.
 */
final class KnownPlaces {

    private final PlaceRepository places;
    private final SourceConfigRepository sources;

    KnownPlaces(PlaceRepository places, SourceConfigRepository sources) {
        this.places = places;
        this.sources = sources;
    }

    List<Place> of(List<SpellingTask> spellings) {
        if (spellings.isEmpty()) {
            return List.of();
        }
        PlaceTree tree = new PlaceTree(places.findAll(), places.findAliasesByKind(Set.of(AliasKind.RESOLVED)));
        Set<String> codes = new LinkedHashSet<>();
        boolean unnamed = false;
        for (SpellingTask task : spellings) {
            Set<String> named = CountryNames.namedIn(task.spelling().raw());
            unnamed |= named.isEmpty();
            codes.addAll(named);
        }
        if (unnamed) {
            sources.findAll().stream()
                    .flatMap(source -> locationCountries(source, tree))
                    .forEach(codes::add);
        }
        Set<Place> countries = new LinkedHashSet<>();
        codes.forEach(code -> tree.countryByCode(code).ifPresent(countries::add));
        if (countries.isEmpty()) {
            return tree.places().stream()
                    .filter(place -> place.kind() != PlaceKind.COUNTRY)
                    .toList();
        }
        return tree.places().stream()
                .filter(place -> place.kind() != PlaceKind.COUNTRY)
                .filter(place -> countries.contains(tree.path(place).getLast()))
                .toList();
    }

    /**
     * The codes of the countries the switched on sources search in: those of the site itself and those of the
     * source's locations. A country is stored for other reasons too, a vacancy abroad is enough.
     */
    Set<String> searchCountries(SourceCountries ofSites, PlaceTree tree) {
        return sources.findAll().stream()
                .filter(SourceConfig::enabled)
                .flatMap(source -> Stream.concat(ofSites.of(source.id()).stream(), locationCountries(source, tree)))
                .collect(Collectors.toUnmodifiableSet());
    }

    /**
     * The country of the place a location is linked to; for one not linked, the country it names or the country of
     * the places its spelling is marked with.
     */
    private Stream<String> locationCountries(SourceConfig source, PlaceTree tree) {
        return source.locations().stream().flatMap(location -> {
            String placeId = location.placeId();
            if (placeId != null) {
                return countriesOf(Stream.of(placeId), tree);
            }
            Optional<String> named = CountryNames.codeOf(location.query());
            if (named.isPresent()) {
                return named.stream();
            }
            return countriesOf(
                    PlaceKey.of(location.query()).flatMap(places::findAlias).stream()
                            .map(PlaceAlias::state)
                            .flatMap(state -> state.placeIds().stream()),
                    tree);
        });
    }

    private static Stream<String> countriesOf(Stream<String> placeIds, PlaceTree tree) {
        return placeIds.flatMap(id -> tree.byId(id).stream())
                .map(place -> tree.path(place).getLast())
                .map(Place::code)
                .flatMap(Stream::ofNullable);
    }
}
