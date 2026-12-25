package io.github.akolpako.jobscrawler.application.model;

import io.github.akolpako.jobscrawler.application.port.in.model.ConfigureModelUseCase;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelSettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelTables;
import io.github.akolpako.jobscrawler.domain.model.AiSettings;
import io.github.akolpako.jobscrawler.domain.model.ModelSettings;
import io.github.akolpako.jobscrawler.domain.model.PreferenceTables;

/** Reads and saves the plan for a client that knows only one tier or two models. */
public class ModelSettingsService implements ConfigureModelUseCase {

    private final ModelSettingsRepository settings;
    private final PreferenceTables tiers;
    private final ModelTables tables;

    public ModelSettingsService(ModelSettingsRepository settings, PreferenceTables tiers, ModelTables tables) {
        this.settings = settings;
        this.tiers = tiers;
        this.tables = tables;
    }

    @Override
    public ModelSettings settings() {
        return stored().shown();
    }

    @Override
    public ModelSettings saveSettings(ModelSettings changed) {
        AiSettings saved = settings.save(stored().saved(tiers.check(changed)));
        return new PairSettings(saved, new TaskModels(tables)).shown();
    }

    private PairSettings stored() {
        return new PairSettings(settings.find().orElse(AiSettings.UNSAVED), new TaskModels(tables));
    }
}
