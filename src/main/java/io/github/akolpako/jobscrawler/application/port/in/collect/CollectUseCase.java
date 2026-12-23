package io.github.akolpako.jobscrawler.application.port.in.collect;

import io.github.akolpako.jobscrawler.application.port.in.config.SourceWithoutAdapterException;
import io.github.akolpako.jobscrawler.application.port.in.config.UnknownSourceException;
import io.github.akolpako.jobscrawler.application.port.in.shared.SettingsNotConfiguredException;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Collects vacancies from the sources. One collection runs at a time. */
public interface CollectUseCase {

    /**
     * Starts a collection in the background: one {@code collect} run per source, all recorded before this method
     * returns. A source without an adapter gets a failed run and the others go on.
     *
     * @return ids of the runs, one per source, ordered by source id
     * @throws CollectionInProgressException  when a collection is still running
     * @throws UnknownSourceException         when {@link CollectCommand#source()} names no configured source
     * @throws SourceWithoutAdapterException   when {@link CollectCommand#source()} names a source without adapter
     * @throws SettingsNotConfiguredException when the settings are not configured yet
     */
    List<String> start(CollectCommand command);

    /**
     * Starts every enabled source for the schedule that fell due at {@code due}. Every instance calls it
     * for the same moment; one collects. Nothing starts when a collection is running, or when one started a minute
     * before {@code due} or later, whatever started it: another instance got there first, or the user did.
     *
     * @return ids of the runs, as {@link #start}; empty when nothing started
     * @throws SettingsNotConfiguredException when the settings are not configured yet
     */
    Optional<List<String>> startScheduled(Instant due);

    /**
     * Starts every enabled source on startup when the server missed collections: the latest run of a source that
     * collected started more than a day ago. A dry run, a skipped run and a run that failed or was blocked did not
     * collect; a run the user stopped counts as one that did. Nothing starts on a database where no run ever collected, when a collection is running, or when one
     * started in the last minute (another instance starting at the same time).
     *
     * @return ids of the runs, as {@link #start}; empty when nothing started
     * @throws SettingsNotConfiguredException when the settings are not configured yet
     */
    Optional<List<String>> startAfterDowntime();

    /**
     * Asks a launch to stop, on whatever instance it runs: its sources send nothing more after the request on its way,
     * those not started yet send nothing at all, and what was collected stays. The runs end ok, marked {@link
     * io.github.akolpako.jobscrawler.domain.run.RunMark#STOPPED}. A second call changes nothing.
     *
     * @return the runs of the launch, ordered by source; empty when there is no such launch
     * @throws IllegalTransitionException when the launch has ended
     */
    Optional<List<Run>> stop(String launchId);

    /**
     * Closes the runs left {@code running} by a server that stopped in the middle of them: failed, or ended as
     * stopped when the user had asked for it. Called once on startup.
     *
     * @return how many runs were closed
     */
    int failInterruptedRuns();
}
