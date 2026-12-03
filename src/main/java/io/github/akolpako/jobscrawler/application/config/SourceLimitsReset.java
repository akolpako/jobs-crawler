package io.github.akolpako.jobscrawler.application.config;

import io.github.akolpako.jobscrawler.application.collect.CollectJournal;
import io.github.akolpako.jobscrawler.application.collect.SourceAdapters;
import io.github.akolpako.jobscrawler.application.collect.SourceUsage;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectionInProgressException;
import io.github.akolpako.jobscrawler.application.port.in.config.ResetSourceLimitsUseCase;
import io.github.akolpako.jobscrawler.application.port.in.config.SourceOverview;
import io.github.akolpako.jobscrawler.application.port.in.config.SourceWithoutAdapterException;
import io.github.akolpako.jobscrawler.application.port.in.config.UnknownSourceException;
import io.github.akolpako.jobscrawler.application.port.out.collect.CollectLock;
import io.github.akolpako.jobscrawler.application.port.out.config.SourceConfigRepository;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;

/**
 * Resets a source's limits with the collect lock held: a running collection keeps requests it reserved in memory and
 * would go on spending them over the fresh budget, so the reset waits until no collection runs on any instance.
 */
public class SourceLimitsReset implements ResetSourceLimitsUseCase {

    private final SourceConfigRepository sources;
    private final SourceAdapters adapters;
    private final CollectLock collectLock;
    private final CollectJournal journal;
    private final SourceUsage usage;

    public SourceLimitsReset(
            SourceConfigRepository sources,
            SourceAdapters adapters,
            CollectLock collectLock,
            CollectJournal journal,
            SourceUsage usage) {
        this.sources = sources;
        this.adapters = adapters;
        this.collectLock = collectLock;
        this.journal = journal;
        this.usage = usage;
    }

    @Override
    public SourceOverview resetLimits(String sourceId) {
        SourceConfig config = sources.findById(sourceId).orElseThrow(() -> new UnknownSourceException(sourceId));
        if (!adapters.has(sourceId)) {
            throw new SourceWithoutAdapterException(sourceId);
        }
        CollectLock.Held held =
                collectLock.tryAcquire().orElseThrow(() -> new CollectionInProgressException(journal.runningIds()));
        try {
            usage.reset(sourceId);
        } finally {
            held.release();
        }
        return usage.overview(config, adapters);
    }
}
