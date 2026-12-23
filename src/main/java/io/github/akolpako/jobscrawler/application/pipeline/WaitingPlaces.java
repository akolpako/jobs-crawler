package io.github.akolpako.jobscrawler.application.pipeline;

import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.Attention;
import io.github.akolpako.jobscrawler.application.port.in.pipeline.Pipeline.PlacesWaiting;
import io.github.akolpako.jobscrawler.application.port.out.place.PlaceRepository;
import io.github.akolpako.jobscrawler.domain.place.Place;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The places that wait for the user: the spellings {@linkplain
 * io.github.akolpako.jobscrawler.domain.place.PlaceAlias#leftToUser left to them} and the places that look like
 * another one, which the server never merges itself. A spelling is counted here once: the queue of the agent counts
 * vacancies, not spellings.
 */
public final class WaitingPlaces {

    private final PlaceRepository places;

    public WaitingPlaces(PlaceRepository places) {
        this.places = places;
    }

    /** Adds one notice for all of them; none when nothing waits. */
    void addTo(List<Attention> attention) {
        int unrecognised = places.findAliasesLeftToUser().size();
        List<Place> all = places.findAll();
        Set<String> stored =
                all.stream().map(Place::id).filter(Objects::nonNull).collect(Collectors.toSet());
        int duplicates = (int) all.stream()
                .map(Place::possibleDuplicateOf)
                .filter(other -> other != null && stored.contains(other))
                .count();
        if (unrecognised + duplicates > 0) {
            attention.add(new PlacesWaiting(unrecognised, duplicates));
        }
    }
}
