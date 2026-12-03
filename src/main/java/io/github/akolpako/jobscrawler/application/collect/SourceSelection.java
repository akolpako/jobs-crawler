package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.port.in.collect.CollectCommand;
import io.github.akolpako.jobscrawler.application.port.in.config.SourceWithoutAdapterException;
import io.github.akolpako.jobscrawler.application.port.in.config.UnknownSourceException;
import io.github.akolpako.jobscrawler.application.port.out.collect.VacancySource;
import io.github.akolpako.jobscrawler.application.port.out.config.SourceConfigRepository;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import java.util.List;
import java.util.Optional;

/** Picks the sources a collection searches. A config without an adapter is never collected and gets no run. */
public final class SourceSelection {

    private final SourceConfigRepository configs;
    private final SourceAdapters adapters;

    public SourceSelection(SourceConfigRepository configs, SourceAdapters adapters) {
        this.configs = configs;
        this.adapters = adapters;
    }

    /**
     * The enabled sources this server has an adapter for, or the one the command names.
     *
     * @throws UnknownSourceException        when the named source has no config
     * @throws SourceWithoutAdapterException when the named source has no adapter
     */
    List<SelectedSource> select(CollectCommand command) {
        String only = command.source();
        if (only == null) {
            return configs.findAll().stream()
                    .filter(SourceConfig::enabled)
                    .flatMap(config ->
                            adapters.find(config.id()).map(adapter -> new SelectedSource(config, adapter)).stream())
                    .toList();
        }
        SourceConfig config = configs.findById(only).orElseThrow(() -> new UnknownSourceException(only));
        Optional<VacancySource> adapter = adapters.find(only);
        if (adapter.isEmpty()) {
            throw new SourceWithoutAdapterException(only);
        }
        return List.of(new SelectedSource(config, adapter.get()));
    }
}
