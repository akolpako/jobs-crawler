package io.github.akolpako.jobscrawler.application.port.in.place;

import io.github.akolpako.jobscrawler.domain.place.PlaceStep;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A town or a region of the server's directory a spelling may name. A hint: the agent may answer another place.
 *
 * @param region     the name of the town's region; {@code null} for a region itself and for a town whose region the
 *                   directory does not know
 * @param country    its ISO 3166 code
 * @param population {@code null} for a region and for a town whose population the directory does not know
 * @param path       the path that answers it, by its id when it is stored already
 */
public record PlaceCandidate(
        String name,
        @Nullable String region,
        String country,
        @Nullable Long population,
        List<PlaceStep> path) {

    public PlaceCandidate {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(country, "country");
        path = List.copyOf(path);
    }
}
