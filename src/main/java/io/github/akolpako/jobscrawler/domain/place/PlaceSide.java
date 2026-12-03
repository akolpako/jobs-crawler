package io.github.akolpako.jobscrawler.domain.place;

import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * The place of one vacancy of a pair, as {@link PlaceRelation} compares it.
 *
 * @param placeKey the key of its city; {@code null} when the source gave no city
 * @param firstKey the key of its city up to the first comma or semicolon; {@code null} when the source gave no city
 * @param state    the state of the spelling of its city; {@code null} when there is no city or the spelling is not
 *                 stored yet, which counts as not recognised
 */
public record PlaceSide(
        @Nullable String placeKey,
        @Nullable String firstKey,
        @Nullable AliasState state) {

    /** The side of a vacancy with {@code city}, whose spelling is in {@code state}. */
    public static PlaceSide of(@Nullable String city, @Nullable AliasState state) {
        Optional<String> key = PlaceKey.of(city);
        return new PlaceSide(key.orElse(null), PlaceKey.firstOf(city).orElse(null), key.isEmpty() ? null : state);
    }

    boolean noCity() {
        return placeKey == null;
    }

    boolean remote() {
        return state instanceof AliasState.Remote;
    }

    boolean unrecognised() {
        return placeKey != null && !(state instanceof AliasState.Resolved) && !remote();
    }

    /** Whether both cities have the same key, or the same key up to the first comma. */
    boolean sameSpellingAs(PlaceSide other) {
        return (placeKey != null && placeKey.equals(other.placeKey))
                || (firstKey != null && firstKey.equals(other.firstKey));
    }
}
