package io.github.akolpako.jobscrawler.application.port.in.model;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * What the form of the plan needs.
 *
 * @param pricesAsOf the oldest of the dates the prices were looked up
 */
public record ModelOptions(List<ProviderOption> providers, List<PresetOption> presets, LocalDate pricesAsOf) {

    public ModelOptions {
        providers = List.copyOf(providers);
        presets = List.copyOf(presets);
        Objects.requireNonNull(pricesAsOf, "pricesAsOf");
    }
}
