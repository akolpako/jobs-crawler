package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.port.in.collect.CollectCommand;
import io.github.akolpako.jobscrawler.application.port.out.collect.LimitResets;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.application.shared.OptimisticRetry;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.run.NextRun;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunMark;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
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
     * Fails the collect runs left {@code running}. Called with the collect lock held: nobody is collecting, so they
     * were interrupted. Evaluation runs are left alone, their leases end them.
     */
    public int failRunning() {
        int failed = 0;
        for (Run found : runs.findByStatus(RunStatus.RUNNING)) {
            if (found.stage() == RunStage.COLLECT && failInterrupted(found)) {
                failed++;
            }
        }
        return failed;
    }

    private boolean failInterrupted(Run found) {
        String id = Objects.requireNonNull(found.id(), "stored run has no id");
        boolean[] first = {true};
        return OptimisticRetry.call(() -> {
            Run run = first[0] ? found : runs.findById(id).orElse(null);
            first[0] = false;
            if (run == null || run.status() != RunStatus.RUNNING) {
                return false;
            }
            run.fail(CollectService.INTERRUPTED, clock.instant());
            runs.update(run);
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

    /** Whether a collection that collected cards started after {@code since}. */
    boolean collectedAfter(Instant since) {
        return runs.findLatestCollected()
                .filter(run -> run.startedAt().isAfter(since))
                .isPresent();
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
        run.skipPaused(next, minIntervalMinutes, reason, now);
        Run skipped = runs.update(run);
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
                if (run.status() == RunStatus.RUNNING) {
                    run.mark(RunMark.SKIPPED);
                    run.fail("The collection did not start: " + cause, now);
                    runs.update(run);
                }
            } catch (RuntimeException e) {
                cause.addSuppressed(e);
            }
        }
    }
}
