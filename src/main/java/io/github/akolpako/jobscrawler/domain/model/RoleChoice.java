package io.github.akolpako.jobscrawler.domain.model;

import java.util.Objects;

/** The model a tier gives one role; {@code fallback} when it is not the first of the tier's list. */
public record RoleChoice(String model, boolean fallback) {

    public RoleChoice {
        Objects.requireNonNull(model, "model");
    }
}
