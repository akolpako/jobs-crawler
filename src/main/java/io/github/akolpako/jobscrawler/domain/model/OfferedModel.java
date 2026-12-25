package io.github.akolpako.jobscrawler.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A model the provider lets a key use, as its list of models gives it.
 *
 * @param line      the family of the model; {@code null} when the provider does not give one
 * @param createdAt {@code null} when the provider does not give one
 * @param webSearch whether the model can search the web; {@code null} when the provider does not say
 * @param efforts   the levels of effort it takes; empty when the provider does not say
 */
public record OfferedModel(
        String id,
        String name,
        @Nullable String line,
        ModelLifecycle lifecycle,
        @Nullable Instant createdAt,
        @Nullable Boolean webSearch,
        List<Effort> efforts) {

    public OfferedModel {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(lifecycle, "lifecycle");
        efforts = List.copyOf(efforts);
    }
}
