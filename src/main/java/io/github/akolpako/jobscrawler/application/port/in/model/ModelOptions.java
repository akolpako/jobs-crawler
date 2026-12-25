package io.github.akolpako.jobscrawler.application.port.in.model;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * What the form of the plan needs.
 *
 * @param pricesAsOf the oldest of the dates the prices were looked up
 * @param lastAgentCall {@code null} when no agent has ever called
 */
public record ModelOptions(
        List<ProviderOption> providers,
        List<PresetOption> presets,
        LocalDate pricesAsOf,
        @Nullable Instant lastAgentCall) {

    public ModelOptions {
        providers = List.copyOf(providers);
        presets = List.copyOf(presets);
        Objects.requireNonNull(pricesAsOf, "pricesAsOf");
    }
}
