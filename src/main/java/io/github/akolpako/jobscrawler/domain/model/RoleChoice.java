package io.github.akolpako.jobscrawler.domain.model;

import java.util.Objects;

/**
 * The model a tier gives one role.
 *
 * @param preferred the first model of the tier's list, which {@code model} stands in for when the key may not use it
 */
public record RoleChoice(String model, String preferred) {

    public RoleChoice {
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(preferred, "preferred");
    }

    /** Whether the model is not the first of the tier's list. */
    public boolean fallback() {
        return !model.equals(preferred);
    }
}
