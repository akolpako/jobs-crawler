package io.github.akolpako.jobscrawler.application.place;

import io.github.akolpako.jobscrawler.application.port.in.place.PlaceCandidate;
import io.github.akolpako.jobscrawler.domain.place.KnownRegion;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.place.PlaceKind;
import io.github.akolpako.jobscrawler.domain.place.PlaceStep;
import io.github.akolpako.jobscrawler.domain.place.PlaceTree;
import io.github.akolpako.jobscrawler.domain.place.Town;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * The towns and regions a spelling the {@link PlaceRecognizer} cannot decide may name, for the agent to choose from.
 * A town is offered only when a path tells it from the others: of the towns of a region the largest, and only when
 * its own name leads to it. Read for one call.
 */
final class SpellingCandidates {

    private static final int MOST = 5;

    private final PlaceTree tree;
    private final PlaceDirectory directory;
    private final PlaceRecognizer recognizer;
    private final Set<String> countries;

    /** @param countries the ISO 3166 codes of the countries of search */
    SpellingCandidates(PlaceTree tree, PlaceDirectory directory, Set<String> countries) {
        this.tree = tree;
        this.directory = directory;
        this.recognizer = new PlaceRecognizer(directory);
        this.countries = countries;
    }

    /** At most five, the larger towns first and regions last; none for a spelling that is found or not found. */
    List<PlaceCandidate> of(String spelling) {
        if (!(recognizer.recognize(spelling, countries) instanceof Recognition.Ambiguous(List<DirectoryPlace> named))) {
            return List.of();
        }
        Set<String> regions = new HashSet<>();
        List<DirectoryPlace> told = named.stream()
                .filter(directory::foundByItsName)
                .filter(place -> regions.add(regionOf(place)))
                .toList();
        StoredTowns stored =
                StoredTowns.of(told.stream().flatMap(SpellingCandidates::town).toList(), tree, directory);
        return told.stream()
                .flatMap(place -> candidate(place, stored).stream())
                .limit(MOST)
                .toList();
    }

    private static String regionOf(DirectoryPlace place) {
        return switch (place) {
            case DirectoryPlace.OfTown of ->
                Objects.requireNonNullElse(of.town().region(), of.town().country());
            case DirectoryPlace.OfRegion(KnownRegion region) -> region.code();
        };
    }

    private static Stream<Town> town(DirectoryPlace place) {
        return place instanceof DirectoryPlace.OfTown of ? Stream.of(of.town()) : Stream.empty();
    }

    private List<PlaceCandidate> candidate(DirectoryPlace place, StoredTowns stored) {
        return switch (place) {
            case DirectoryPlace.OfRegion(KnownRegion region) ->
                List.of(new PlaceCandidate(
                        place.name(),
                        null,
                        region.country(),
                        null,
                        tree.byCode(PlaceKind.REGION, region.code())
                                .map(SpellingCandidates::known)
                                .orElseGet(place::path)));
            case DirectoryPlace.OfTown of when stored.mayHold(of.town()) -> List.of();
            case DirectoryPlace.OfTown(Town town, KnownRegion region) ->
                List.of(new PlaceCandidate(
                        town.name(),
                        region == null ? null : PlaceDirectory.nameOf(region),
                        town.country(),
                        populationOf(town),
                        stored.placeOf(town).map(SpellingCandidates::known).orElseGet(place::path)));
        };
    }

    private static @Nullable Long populationOf(Town town) {
        return town.population() == 0 ? null : town.population();
    }

    private static List<PlaceStep> known(Place place) {
        return List.of(PlaceStep.known(Objects.requireNonNull(place.id(), "a stored place has an id")));
    }
}
