package io.github.akolpako.jobscrawler.adapter.in.rest.model;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.RoleChoice;
import org.jspecify.annotations.Nullable;

/**
 * The model a preset gives one task.
 *
 * @param insteadOf the first model of the preset's list that {@code model} stands in for; {@code null} when it stands
 *     in for none
 */
record PresetModelBody(
        @KeysOf(AiTask.class) String task,
        String model,
        @Nullable String insteadOf) {

    static PresetModelBody from(AiTask task, RoleChoice choice) {
        return new PresetModelBody(ApiKeys.of(task), choice.model(), choice.fallback() ? choice.preferred() : null);
    }
}
