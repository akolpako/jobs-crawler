package io.github.akolpako.jobscrawler.domain.place;

import java.util.Set;

/**
 * The level of a place, from the top down. A region is the first level of division of any country: a canton, a
 * state, a land. A district is the part of a city some sites name.
 */
public enum PlaceKind {
    COUNTRY,
    REGION,
    CITY,
    DISTRICT;

    /** The kinds a place of this kind may stand in; a city may skip the region. */
    Set<PlaceKind> parents() {
        return switch (this) {
            case COUNTRY -> Set.of();
            case REGION -> Set.of(COUNTRY);
            case CITY -> Set.of(COUNTRY, REGION);
            case DISTRICT -> Set.of(CITY);
        };
    }
}
