package io.github.akolpako.jobscrawler.application.port.in.model;

import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.RoleChoice;
import java.util.Map;
import java.util.Objects;

/**
 * What a preset gives now.
 *
 * @param models the model of each task; without the tasks it has no available model for
 */
public record PresetOption(ModelTier tier, Map<AiTask, RoleChoice> models) {

    public PresetOption {
        Objects.requireNonNull(tier, "tier");
        models = Map.copyOf(models);
    }
}
