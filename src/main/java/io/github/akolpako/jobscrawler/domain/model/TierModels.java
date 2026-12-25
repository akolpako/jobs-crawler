package io.github.akolpako.jobscrawler.domain.model;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The ids a tier takes for each task, the preferred first: the target model, its predecessor in the same line, then a
 * model of the neighbouring tier.
 */
public record TierModels(Map<AiTask, List<String>> tasks) {

    /** A tier the table does not fill. */
    public static final TierModels NONE = new TierModels(Map.of());

    public TierModels {
        Map<AiTask, List<String>> copy = new EnumMap<>(AiTask.class);
        tasks.forEach((task, ids) -> copy.put(task, List.copyOf(ids)));
        tasks = Map.copyOf(copy);
    }

    /** The ids for the task; empty when the tier gives it none. */
    public List<String> of(AiTask task) {
        return tasks.getOrDefault(task, List.of());
    }
}
