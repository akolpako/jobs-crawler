package io.github.akolpako.jobscrawler.application.port.in.config;

/** Forgets the config of a source this server has no adapter for. Its vacancies and runs stay. */
public interface RemoveSourceUseCase {

    /**
     * Removes the config of the source stored with {@code version}.
     *
     * @throws UnknownSourceException when no source has the id
     * @throws io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException when this server has an
     *         adapter for the source or a collect run of it is running
     * @throws io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException when the stored
     *         config has another version
     */
    void remove(String sourceId, long version);
}
