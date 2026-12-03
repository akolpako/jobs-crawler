package io.github.akolpako.jobscrawler.domain.place;

import java.util.List;
import java.util.Objects;

/**
 * A first-level region of a country as ISO 3166-2 and Unicode CLDR know it.
 *
 * @param code  its ISO 3166-2 code, {@code CH-LU}
 * @param name  its English name, {@code Lucerne}
 * @param names every name it is known by, the English one first ({@code Lucerne}, {@code Luzern})
 */
public record KnownRegion(String code, String name, List<String> names) {

    public KnownRegion {
        Objects.requireNonNull(code, "code");
        Objects.requireNonNull(name, "name");
        names = List.copyOf(names);
    }

    /** The ISO 3166 code of its country. */
    public String country() {
        return code.substring(0, 2);
    }
}
