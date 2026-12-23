package io.github.akolpako.jobscrawler.application.port.out.run;

import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.application.port.out.shared.ResultPage;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Journal of pipeline runs. At most one run of a stage and source is running at a time. Every write raises the
 * version; a write of an older version is refused.
 *
 * <p>The methods marked as lists are for reading only: their runs carry the last of their
 * {@link Run#requests() requests} and no version, so {@link #update} refuses them.
 */
public interface RunRepository {

    /**
     * Stores a new run and assigns its id.
     *
     * @return the stored run with its id and first version
     * @throws IllegalArgumentException when the run already has an id
     * @throws DuplicateRunException    when the run is running and a running run of its stage, source and built-in
     *     run is stored
     */
    Run insert(Run run);

    /**
     * Replaces a stored run.
     *
     * @return the run as stored, with its new version
     * @throws IllegalArgumentException  when the run has no id or no version
     * @throws ConcurrentUpdateException when the stored run has another version or is gone
     */
    Run update(Run run);

    Optional<Run> findById(String id);

    /** Ordered by start, oldest first. */
    List<Run> findByStatus(RunStatus status);

    /** The run of the stage that started last, of any source and in any status. */
    Optional<Run> findLatest(RunStage stage);

    /** The run of the stage and source that started last, in any status. */
    Optional<Run> findLatest(RunStage stage, String source);

    /** Every run, latest start first. A list. */
    ResultPage<Run> findRecent(Paging paging);

    /**
     * The latest collect run of the source that sent requests to it, in any status and dry runs included: every
     * collect run of the source except those marked {@link io.github.akolpako.jobscrawler.domain.run.RunMark#SKIPPED}.
     */
    Optional<Run> findLastAttempt(String source);

    /**
     * The latest collect runs of the source that sent it requests, latest start first, at most {@code limit}: not
     * marked {@link io.github.akolpako.jobscrawler.domain.run.RunMark#SKIPPED}, in any status and dry runs included, with
     * {@code counters.requests} above zero or marked {@link io.github.akolpako.jobscrawler.domain.run.RunMark#BLOCKED}.
     * A list.
     */
    List<Run> findRecentAttempts(String source, int limit);

    /**
     * The latest collect runs of the source that read their search results to the end, latest start first, at most
     * {@code limit}: not a dry run, ended {@code ok} and not marked
     * {@link io.github.akolpako.jobscrawler.domain.run.RunMark#BLOCKED},
     * {@link io.github.akolpako.jobscrawler.domain.run.RunMark#THROTTLED},
     * {@link io.github.akolpako.jobscrawler.domain.run.RunMark#BUDGET},
     * {@link io.github.akolpako.jobscrawler.domain.run.RunMark#SKIPPED},
     * {@link io.github.akolpako.jobscrawler.domain.run.RunMark#EMPTY} or
     * {@link io.github.akolpako.jobscrawler.domain.run.RunMark#STOPPED}. A list.
     */
    List<Run> findRecentSearched(String source, int limit);

    /**
     * When the collect runs of the source counted by {@link #findRecentSearched} started after {@code after}, earliest
     * first; a run stopped at its page cap is among them. A list.
     */
    List<Instant> findSearchedSince(String source, Instant after);

    /**
     * The latest collect run of any source that collected: not a dry run, ended {@code ok} and not marked
     * {@link io.github.akolpako.jobscrawler.domain.run.RunMark#SKIPPED} or
     * {@link io.github.akolpako.jobscrawler.domain.run.RunMark#BLOCKED}. A run that found nothing counts, and
     * so does every run marked {@link io.github.akolpako.jobscrawler.domain.run.RunMark#STOPPED}, whatever its other
     * marks: the user stopped it, so nothing starts it again.
     */
    Optional<Run> findLatestCollected();

    /** The run of the stage that started last among those the agent submitted to; for evaluation stages. */
    Optional<Run> findLatestSubmitted(RunStage stage);

    /** The runs of one stage that started at {@code since} or later, latest start first. A list. */
    List<Run> findStartedSince(RunStage stage, Instant since);

    /** The runs of one stage, latest start first. A list. */
    ResultPage<Run> findRecent(RunStage stage, Paging paging);

    /**
     * Collect runs by launch, latest launch first; {@code total} counts launches. The runs of a launch share its
     * {@link Run#launchId()} and are ordered by source; a run stored before launches existed is a launch of its own.
     * A list.
     */
    ResultPage<List<Run>> findLaunches(Paging paging);

    /**
     * The collect runs of one launch, ordered by source; empty when there is none. A run stored before launches
     * existed is found by its own id. A list.
     */
    List<Run> findLaunch(String launchId);

    /**
     * Whether the user asked the running collect run {@code id} to stop, read without the rest of the run; {@code
     * false} also when the run has ended or is not stored.
     */
    boolean isStopRequested(String id);
}
