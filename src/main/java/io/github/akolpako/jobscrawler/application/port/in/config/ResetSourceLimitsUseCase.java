package io.github.akolpako.jobscrawler.application.port.in.config;

import io.github.akolpako.jobscrawler.application.port.in.collect.CollectionInProgressException;

/** Resets by hand a source's daily request budget, the interval between its runs and the cooldown after blocks. */
public interface ResetSourceLimitsUseCase {

    /**
     * Resets the limits of the source and answers it as it is now.
     *
     * @throws UnknownSourceException            when no source has the id
     * @throws SourceWithoutAdapterException     when this server has no adapter for the source
     * @throws CollectionInProgressException    while any collection runs; nothing is written then
     */
    SourceOverview resetLimits(String sourceId);
}
