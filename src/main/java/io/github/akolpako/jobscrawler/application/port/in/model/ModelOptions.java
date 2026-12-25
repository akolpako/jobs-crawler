package io.github.akolpako.jobscrawler.application.port.in.model;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * What the form of the plan needs.
 *
 * @param typicalVacancies how many vacancies a typical run has
 * @param pricesAsOf the oldest of the dates the prices were looked up
 * @param lastAgentCall {@code null} when no agent has ever called
 */
public record ModelOptions(
        List<TaskOption> tasks,
        List<ProviderOption> providers,
        List<PresetOption> presets,
        int typicalVacancies,
        LocalDate pricesAsOf,
        @Nullable Instant lastAgentCall) {

    public ModelOptions {
        tasks = List.copyOf(tasks);
        providers = List.copyOf(providers);
        presets = List.copyOf(presets);
        Objects.requireNonNull(pricesAsOf, "pricesAsOf");
    }
}
