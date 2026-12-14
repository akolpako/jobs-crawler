package io.github.akolpako.jobscrawler.application.config;

import io.github.akolpako.jobscrawler.application.collect.SourceAdapters;
import io.github.akolpako.jobscrawler.application.port.in.config.RemoveSourceUseCase;
import io.github.akolpako.jobscrawler.application.port.in.config.UnknownSourceException;
import io.github.akolpako.jobscrawler.application.port.out.config.SourceConfigRepository;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;

/**
 * Removes a config only while this server cannot collect the source. A running run of it then belongs to an instance
 * that has the adapter, or was left by one that stopped; both are waited out.
 */
public class SourceRemoval implements RemoveSourceUseCase {

    private final SourceConfigRepository sources;
    private final SourceAdapters adapters;
    private final RunRepository runs;

    public SourceRemoval(SourceConfigRepository sources, SourceAdapters adapters, RunRepository runs) {
        this.sources = sources;
        this.adapters = adapters;
        this.runs = runs;
    }

    @Override
    public void remove(String sourceId, long version) {
        SourceConfig stored = sources.findById(sourceId).orElseThrow(() -> new UnknownSourceException(sourceId));
        if (adapters.has(sourceId)) {
            throw new IllegalTransitionException(ConfigurationRefusal.SOURCE_HAS_ADAPTER.with(adapters.name(sourceId)));
        }
        if (isCollecting(sourceId)) {
            throw new IllegalTransitionException(ConfigurationRefusal.SOURCE_RUNNING.with(sourceId));
        }
        sources.delete(stored.withVersion(version));
    }

    private boolean isCollecting(String sourceId) {
        return runs.findByStatus(RunStatus.RUNNING).stream()
                .anyMatch(run -> run.stage() == RunStage.COLLECT && sourceId.equals(run.source()));
    }
}
