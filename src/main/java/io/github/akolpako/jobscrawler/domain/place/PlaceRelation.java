package io.github.akolpako.jobscrawler.domain.place;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * How the places of two vacancies relate, closest first; a pair of vacancies takes the closest pair of their places.
 * A district counts as its city. Different cities of one region do not allow a merge: a company posts one vacancy
 * for two offices, and these are two positions. Unrecognised spellings do not either, unless they are spelled alike:
 * the check for duplicates runs before the agent marks them.
 */
public enum PlaceRelation {
    /** A place in common, or an unrecognised spelling with the same key. */
    SAME(true),
    /** One side is a region or a country the other's place stands in. */
    CONTAINS(true),
    /** One side has no city, is remote or has a spelling that gets no place. */
    UNKNOWN(true),
    /** Different cities of one region. */
    SAME_REGION(false),
    /** A spelling not recognised, and the keys differ. */
    UNRESOLVED(false),
    DIFFERENT(false);

    private final boolean allowsMerge;

    PlaceRelation(boolean allowsMerge) {
        this.allowsMerge = allowsMerge;
    }

    public boolean allowsMerge() {
        return allowsMerge;
    }

    public static PlaceRelation between(PlaceSide one, PlaceSide other, PlaceTree tree) {
        if ((one.unrecognised() || other.unrecognised()) && one.sameSpellingAs(other)) {
            return SAME;
        }
        if (one.noCity() || other.noCity() || one.remote() || other.remote()) {
            return UNKNOWN;
        }
        if (one.unrecognised() || other.unrecognised()) {
            return UNRESOLVED;
        }
        List<String> ours = placeIds(one);
        List<String> theirs = placeIds(other);
        return ours.stream()
                .flatMap(ourId -> theirs.stream().map(theirId -> between(ourId, theirId, tree)))
                .min(Comparator.naturalOrder())
                .orElse(DIFFERENT);
    }

    private static List<String> placeIds(PlaceSide side) {
        return Objects.requireNonNull(side.state(), "a recognised side has a state")
                .placeIds();
    }

    private static PlaceRelation between(String ourId, String theirId, PlaceTree tree) {
        Optional<Place> ours = tree.byId(ourId).map(place -> cityOf(place, tree));
        Optional<Place> theirs = tree.byId(theirId).map(place -> cityOf(place, tree));
        if (ours.isEmpty() || theirs.isEmpty()) {
            return ourId.equals(theirId) ? SAME : DIFFERENT;
        }
        Place our = ours.get();
        Place their = theirs.get();
        if (Objects.equals(our.id(), their.id())) {
            return SAME;
        }
        if (tree.path(our).contains(their) || tree.path(their).contains(our)) {
            return CONTAINS;
        }
        Optional<Place> ourRegion = regionOf(our, tree);
        if (our.kind() == PlaceKind.CITY
                && their.kind() == PlaceKind.CITY
                && ourRegion.isPresent()
                && ourRegion.equals(regionOf(their, tree))) {
            return SAME_REGION;
        }
        return DIFFERENT;
    }

    private static Place cityOf(Place place, PlaceTree tree) {
        String parentId = place.parentId();
        if (place.kind() != PlaceKind.DISTRICT || parentId == null) {
            return place;
        }
        return tree.byId(parentId).orElse(place);
    }

    private static Optional<Place> regionOf(Place place, PlaceTree tree) {
        return tree.path(place).stream()
                .filter(step -> step.kind() == PlaceKind.REGION)
                .findFirst();
    }
}
