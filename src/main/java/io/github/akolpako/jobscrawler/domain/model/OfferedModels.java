package io.github.akolpako.jobscrawler.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/** The models the provider gave a key at the last check it accepted. */
public record OfferedModels(Instant checkedAt, List<OfferedModel> models) {

    public OfferedModels {
        Objects.requireNonNull(checkedAt, "checkedAt");
        models = List.copyOf(models);
    }
}
