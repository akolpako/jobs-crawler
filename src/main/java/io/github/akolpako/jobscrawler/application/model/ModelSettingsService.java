package io.github.akolpako.jobscrawler.application.model;

import io.github.akolpako.jobscrawler.application.port.in.model.ConfigureModelUseCase;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelSettingsRepository;
import io.github.akolpako.jobscrawler.domain.model.ModelSettings;
import io.github.akolpako.jobscrawler.domain.model.PreferenceTables;

/** Reads and saves the AI settings; the server chooses models itself only for a provider it has a table of. */
public class ModelSettingsService implements ConfigureModelUseCase {

    private final ModelSettingsRepository settings;
    private final PreferenceTables tables;

    public ModelSettingsService(ModelSettingsRepository settings, PreferenceTables tables) {
        this.settings = settings;
        this.tables = tables;
    }

    @Override
    public ModelSettings settings() {
        return settings.find().orElse(ModelSettings.DEFAULT);
    }

    @Override
    public ModelSettings saveSettings(ModelSettings changed) {
        return settings.save(tables.check(changed));
    }
}
