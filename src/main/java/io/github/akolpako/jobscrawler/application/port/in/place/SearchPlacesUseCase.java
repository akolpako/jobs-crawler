package io.github.akolpako.jobscrawler.application.port.in.place;

import io.github.akolpako.jobscrawler.domain.place.PlaceKind;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.Set;

/** Finds places by the beginning of any of their names, among the stored ones and among those the server knows. */
public interface SearchPlacesUseCase {

    /** At most this many places the server knows beyond the stored ones. */
    int MOST = 8;

    /**
     * The places one of whose names starts with {@code text}, case and diacritics aside. What the server knows comes
     * from ISO 3166 for countries, Unicode CLDR for regions and GeoNames for cities: from 5000 people up, and all
     * towns of a stored country whose file is downloaded. The order: a name typed as a whole first, then countries,
     * regions and cities; within a kind the places of stored countries first, then larger ones.
     *
     * @param kinds the kinds to find; empty for all. A region with a city of its name is one line only when both
     *              regions and cities are asked for
     * @throws InvalidValueException when {@code text} has no letter
     */
    PlaceSearch search(String text, Set<PlaceKind> kinds);
}
