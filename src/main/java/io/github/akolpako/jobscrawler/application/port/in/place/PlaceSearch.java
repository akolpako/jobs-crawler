package io.github.akolpako.jobscrawler.application.port.in.place;

import java.util.List;

/**
 * What a search of places found.
 *
 * @param known the stored places, by name
 * @param found what the server knows beyond them, at most {@link SearchPlacesUseCase#MOST}, in the order to show
 * @param more  how many more it knows: the user types another letter
 */
public record PlaceSearch(List<KnownMatch> known, List<FoundPlace> found, int more) {

    public PlaceSearch {
        known = List.copyOf(known);
        found = List.copyOf(found);
    }
}
