package io.github.akolpako.jobscrawler.application.model;

import io.github.akolpako.jobscrawler.application.port.out.model.ModelKeyRepository;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelSettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelTables;
import java.util.Objects;

/**
 * What the built-in evaluation reads of the AI settings, the key and the tables of models.
 *
 * @param keyModels asks the provider for the models of the key and stores them with it
 */
public record ModelAccess(
        ModelSettingsRepository settings, ModelKeyRepository keys, ModelTables tables, ModelKeyService keyModels) {

    public ModelAccess {
        Objects.requireNonNull(settings, "settings");
        Objects.requireNonNull(keys, "keys");
        Objects.requireNonNull(tables, "tables");
        Objects.requireNonNull(keyModels, "keyModels");
    }

    /** Gives each task its model. */
    public TaskModels tasks() {
        return new TaskModels(tables);
    }
}
