package io.github.akolpako.jobscrawler.application.port.in.model;

import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.model.ModelSettings;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;

/** Reads and saves the AI settings of this machine. */
public interface ConfigureModelUseCase {

    /** {@link ModelSettings#DEFAULT} while nothing is saved. */
    ModelSettings settings();

    /**
     * @return the settings as stored, with their new version
     * @throws InvalidValueException     when the server cannot choose the models of their provider itself
     * @throws ConcurrentUpdateException when someone saved in between
     */
    ModelSettings saveSettings(ModelSettings settings);
}
