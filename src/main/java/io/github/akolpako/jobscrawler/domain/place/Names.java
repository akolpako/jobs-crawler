package io.github.akolpako.jobscrawler.domain.place;

import java.util.Collection;
import java.util.Comparator;
import java.util.Optional;

/** Matching the names of a place against a typed text or a spelling, by their {@linkplain PlaceKey keys}. */
public final class Names {

    private Names() {}

    /**
     * The name whose key starts with {@code prefix}, the shortest of them when several do: the one closest to what
     * was typed.
     */
    public static Optional<String> startingWith(Collection<String> names, String prefix) {
        return names.stream()
                .filter(name ->
                        PlaceKey.of(name).filter(key -> key.startsWith(prefix)).isPresent())
                .min(Comparator.comparingInt(String::length));
    }

    /** Whether one of the names has the key {@code key}. */
    public static boolean named(Collection<String> names, String key) {
        return names.stream()
                .anyMatch(name -> PlaceKey.of(name).filter(key::equals).isPresent());
    }
}
