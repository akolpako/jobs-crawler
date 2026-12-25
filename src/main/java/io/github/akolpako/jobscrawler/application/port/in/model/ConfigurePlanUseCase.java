package io.github.akolpako.jobscrawler.application.port.in.model;

import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.model.AiSettings;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;

/** Reads and saves which model does each AI task. */
public interface ConfigurePlanUseCase {

    /**
     * While nothing is saved: {@link AiSettings#UNSAVED} with a key, which the server works with, else
     * {@link AiSettings#EMPTY}.
     */
    AiSettings plan();

    /**
     * Saves the plan. A choice that did not change is not checked again: a model its provider no longer offers does
     * not keep the user from changing another task.
     *
     * @return the plan as stored, with its new version; a model with levels and no level given has its usual one
     * @throws InvalidValueException     when a changed choice does not work, naming its task
     * @throws ConcurrentUpdateException when someone saved in between
     */
    AiSettings savePlan(AiSettings plan);
}
