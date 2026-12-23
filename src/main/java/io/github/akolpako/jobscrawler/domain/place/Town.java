package io.github.akolpako.jobscrawler.domain.place;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A populated place as GeoNames knows it: a city, a town or a village.
 *
 * @param id         its GeoNames id
 * @param name       the name GeoNames gives it, mostly the one used in the place itself ({@code Zürich}), not always
 *                   ({@code Geneva})
 * @param country    the ISO 3166 code of its country
 * @param region     the ISO 3166-2 code of its region; {@code null} when GeoNames gives none or it matches no region
 * @param population {@code 0} when GeoNames does not know it
 * @param otherNames its other names in Latin script ({@code Genf}, {@code Genève}), for some countries also in their
 *                   own ({@code Москва})
 */
public record Town(
        String id, String name, String country, @Nullable String region, long population, List<String> otherNames) {

    public Town {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(country, "country");
        otherNames = List.copyOf(otherNames);
    }

    /** Its name first, then the others. */
    public List<String> names() {
        List<String> names = new ArrayList<>(otherNames.size() + 1);
        names.add(name);
        names.addAll(otherNames);
        return names;
    }

    /** The keys of all its names ({@link PlaceKey}), each once. */
    public List<String> keys() {
        return names().stream()
                .flatMap(any -> PlaceKey.of(any).stream())
                .distinct()
                .toList();
    }
}
