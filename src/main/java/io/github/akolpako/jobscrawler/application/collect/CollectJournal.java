package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.port.in.collect.CollectCommand;
import io.github.akolpako.jobscrawler.application.port.out.collect.LimitResets;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.application.shared.OptimisticRetry;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.run.NextRun;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunMark;
import io.github.akolpako.jobscrawler.domain.run.RunRefusalKey;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.RunState;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The records of collect runs that the collection reads and writes outside the run of a source. */
public final class CollectJournal {

    private static final Logger log = LoggerFactory.getLogger(CollectJournal.class);

    private final RunRepository runs;
    private final LimitResets resets;
    private final Clock clock;

    public CollectJournal(RunRepository runs, LimitResets resets, Clock clock) {
        this.runs = runs;
        this.resets = resets;
        this.clock = clock;
    }

    /** Ids of the collect runs in progress, on any instance. */
    public List<String> runningIds() {
        return runs.findByStatus(RunStatus.RUNNING).stream()
                .filter(run -> run.stage() == RunStage.COLLECT)
                .map(run -> Objects.requireNonNull(run.id(), "stored run has no id"))
                .toList();
    }

    /**
     * Closes the collect runs left {@code running}: as stopped when the user asked them to stop, as failed otherwise.
     * Called with the collect lock held: nobody is collecting, so they were interrupted. Evaluation runs are left
     * alone, their leases end them.
     */
    public int failRunning() {
        int closed = 0;
        for (Run found : runs.findByStatus(RunStatus.RUNNING)) {
            if (found.stage() == RunStage.COLLECT
                    && changeRunning(found, this::closeInterrupted).isPresent()) {
                closed++;
            }
        }
        return closed;
    }

    private void closeInterrupted(Run run) {
        if (!run.stopRequested()) {
            run.fail(CollectService.INTERRUPTED, clock.instant());
            return;
        }
        if (sentNothing(run)) {
            run.mark(RunMark.SKIPPED);
        }
        run.succeed(clock.instant());
    }

    /** A request planned but not recorded may have been sent before the instance died. */
    private static boolean sentNothing(Run run) {
        return run.counters().requests() == 0 && run.state().equals(new RunState.Running(null, true));
    }

    /**
     * Changes a run that is still running and stores it; when it was changed meanwhile, for example by a request to
     * stop, changes the stored copy instead.
     *
     * @return the run as stored; empty when it is no longer running
     */
    private Optional<Run> changeRunning(Run found, Consumer<Run> change) {
        String id = Objects.requireNonNull(found.id(), "stored run has no id");
        boolean[] first = {true};
        return OptimisticRetry.call(() -> {
            Run run = first[0] ? found : runs.findById(id).orElse(null);
            first[0] = false;
            if (run == null || !run.isRunning()) {
                return Optional.empty();
            }
            change.accept(run);
            return Optional.of(runs.update(run));
        });
    }

    /**
     * Asks every running run of a launch to stop; a run asked already is left as it is. A run stored before launches
     * existed is never running any more.
     *
     * @return the runs of the launch after that, ordered by source; empty when there is no such launch
     * @throws IllegalTransitionException when no run of the launch is running
     */
    Optional<List<Run>> requestStop(String launchId) {
        List<Run> launch = runs.findLaunch(launchId);
        if (launch.isEmpty()) {
            return Optional.empty();
        }
        long asked = launch.stream()
                .filter(run -> run.launchId() != null && run.isRunning())
                .filter(this::requestStop)
                .count();
        if (asked == 0) {
            throw new IllegalTransitionException(RunRefusalKey.LAUNCH_NOT_RUNNING.with(launchId));
        }
        return Optional.of(runs.findLaunch(launchId));
    }

    /** @return whether the run is running and asked to stop now */
    private boolean requestStop(Run listed) {
        String id = Objects.requireNonNull(listed.id(), "stored run has no id");
        return OptimisticRetry.call(() -> {
            Run run = runs.findById(id).filter(Run::isRunning).orElse(null);
            if (run == null) {
                return false;
            }
            if (!run.stopRequested()) {
                run.requestStop();
                runs.update(run);
            }
            return true;
        });
    }

    /** Now, by the clock of the collection. */
    Instant now() {
        return clock.instant();
    }

    /** When the latest collect run of the source that read its search to the end started, if any did. */
    Optional<Instant> lastSearchStart(String source) {
        return runs.findRecentSearched(source, 1).stream().findFirst().map(Run::startedAt);
    }

    /** When the latest collect run started, if any did. */
    Optional<Instant> latestStart() {
        return runs.findLatest(RunStage.COLLECT).map(Run::startedAt);
    }

    /** When the latest run that collected started, if any did; see {@link RunRepository#findLatestCollected}. */
    Optional<Instant> latestCollectionStart() {
        return runs.findLatestCollected().map(Run::startedAt);
    }

    /** Stores the run of one source in a collection, see {@link Run#startCollect}. */
    Run start(String source, CollectCommand command, String launchId, Instant now) {
        return runs.insert(Run.startCollect(source, command.dryRun(), launchId, command.trigger(), now));
    }

    /** See {@link SourceCooldown#until}; looked up before the source's new run is stored, or it would find itself. */
    Optional<NextRun> coolingUntil(SourceConfig config, Instant now) {
        return SourceCooldown.until(runs, resets, config, now);
    }

    /** Ends a run that will not collect. */
    Run skip(Run run, NextRun next, int minIntervalMinutes, String reason, Instant now) {
        Run skipped = changeRunning(run, running -> running.skipPaused(next, minIntervalMinutes, reason, now))
                .orElseThrow(() -> new IllegalStateException("Run " + run.id() + " ended before it was skipped"));
        log.info(RunEndLine.of(skipped));
        return skipped;
    }

    /**
     * After the collection failed to start midway, ends the runs it stored as failed and skipped: none of them was
     * launched. A failure to write one is added to {@code cause}, which the caller throws.
     */
    void abandon(List<Run> inserted, RuntimeException cause, Instant now) {
        for (Run run : inserted) {
            try {
                changeRunning(run, running -> {
                    running.mark(RunMark.SKIPPED);
                    running.fail("The collection did not start: " + cause, now);
                });
            } catch (RuntimeException e) {
                cause.addSuppressed(e);
            }
        }
    }
}
