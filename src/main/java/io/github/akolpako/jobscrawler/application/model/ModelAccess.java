package io.github.akolpako.jobscrawler.application.model;

import io.github.akolpako.jobscrawler.application.port.out.model.ModelSettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelTables;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderAccessRepository;
import io.github.akolpako.jobscrawler.domain.model.AiSettings;
import java.util.Objects;

/**
 * What the built-in evaluation reads of the AI settings, the key and the tables of models.
 *
 * @param checks asks the provider for the models of the key and stores them with it
 */
public record ModelAccess(
        ModelSettingsRepository settings,
        ProviderAccessRepository keys,
        ModelTables tables,
        ProviderCheckService checks) {

    public ModelAccess {
        Objects.requireNonNull(settings, "settings");
        Objects.requireNonNull(keys, "keys");
        Objects.requireNonNull(tables, "tables");
        Objects.requireNonNull(checks, "checks");
    }

    /** The settings as they are now. */
    public AiSettings current() {
        return settings.find().orElseGet(() -> UnsavedPlan.atWork(keys));
    }

    /** Gives each task its model. */
    public TaskModels tasks() {
        return new TaskModels(tables);
    }
}
