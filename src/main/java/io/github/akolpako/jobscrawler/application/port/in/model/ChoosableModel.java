package io.github.akolpako.jobscrawler.application.port.in.model;

import io.github.akolpako.jobscrawler.domain.model.ModelLifecycle;
import io.github.akolpako.jobscrawler.domain.model.StepCosts;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A model the form of the AI settings may show: one of the table, one the provider offered the key, or both.
 *
 * @param line      {@code null} when neither the table nor the provider gives one
 * @param lifecycle {@code null} when the provider has not offered the model
 * @param available whether the provider offered it at the last accepted check; {@code null} before such a check
 * @param known     whether the table of the server has it
 * @param webSearch {@code null} when the provider did not say
 * @param cost      the steps of the cost profile on this model; {@code null} without a price
 */
public record ChoosableModel(
        String id,
        String name,
        @Nullable String line,
        @Nullable ModelLifecycle lifecycle,
        @Nullable Boolean available,
        boolean priced,
        boolean known,
        @Nullable Boolean webSearch,
        @Nullable StepCosts cost) {

    public ChoosableModel {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
    }
}
