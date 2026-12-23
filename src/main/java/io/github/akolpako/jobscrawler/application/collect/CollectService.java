package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.port.in.collect.CollectCommand;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectUseCase;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectionInProgressException;
import io.github.akolpako.jobscrawler.application.port.out.collect.CollectLock;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunTrigger;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;

/**
 * Runs collections: prepares one with {@link CollectPreparation}, then collects every source it selected on its own
 * task. The runs of one {@code start} share a launch id and carry the trigger of the command.
 *
 * <p>One collection runs at a time on all instances: {@code start} takes the {@link CollectLock} and holds it until
 * the last source of the collection finished. Whoever holds it closes the collect runs left {@code running}: nobody
 * else is collecting. The schedule and the startup after downtime fire on every instance; the first to take the lock
 * collects, the others find its runs once they get the lock and start nothing.
 */
public class CollectService implements CollectUseCase {

    static final String INTERRUPTED = "The server stopped while the run was in progress";

    /**
     * Collections started this close to each other are one: instances fire the schedule or start up at about the
     * same time, give or take their clocks.
     */
    static final Duration SIMULTANEOUS = Duration.ofMinutes(1);

    /** On startup, a collection starts when none collected for this long. */
    static final Duration DOWNTIME = Duration.ofDays(1);

    private final CollectLock collectLock;
    private final CollectJournal journal;
    private final CollectPreparation preparation;
    private final Executor executor;
    private final Clock clock;

    public CollectService(
            CollectLock collectLock,
            CollectJournal journal,
            CollectPreparation preparation,
            Executor executor,
            Clock clock) {
        this.collectLock = collectLock;
        this.journal = journal;
        this.preparation = preparation;
        this.executor = executor;
        this.clock = clock;
    }

    @Override
    public List<String> start(CollectCommand command) {
        CollectLock.Held held =
                collectLock.tryAcquire().orElseThrow(() -> new CollectionInProgressException(journal.runningIds()));
        return launch(held, command);
    }

    @Override
    public Optional<List<String>> startScheduled(Instant due) {
        return startUnlessLaunchedSince(new CollectCommand(null, false, RunTrigger.SCHEDULE), due.minus(SIMULTANEOUS));
    }

    @Override
    public Optional<List<String>> startAfterDowntime() {
        Instant now = clock.instant();
        boolean missed = journal.latestCollectionStart()
                .filter(started -> !started.isAfter(now.minus(DOWNTIME)))
                .isPresent();
        if (!missed) {
            return Optional.empty();
        }
        return startUnlessLaunchedSince(new CollectCommand(null, false, RunTrigger.STARTUP), now.minus(SIMULTANEOUS));
    }

    @Override
    public Optional<List<Run>> stop(String launchId) {
        return journal.requestStop(launchId);
    }

    @Override
    public int failInterruptedRuns() {
        Optional<CollectLock.Held> held = collectLock.tryAcquire();
        if (held.isEmpty()) {
            return 0;
        }
        try {
            return journal.failRunning();
        } finally {
            held.get().release();
        }
    }

    /**
     * Starts the collection unless a collect run started at {@code since} or later. Checked with the collect lock
     * held, so an instance that comes second sees the runs of the first one.
     */
    private Optional<List<String>> startUnlessLaunchedSince(CollectCommand command, Instant since) {
        Optional<CollectLock.Held> taken = collectLock.tryAcquire();
        if (taken.isEmpty()) {
            return Optional.empty();
        }
        CollectLock.Held held = taken.get();
        boolean launched;
        try {
            launched = journal.latestStart()
                    .filter(started -> !started.isBefore(since))
                    .isPresent();
        } catch (RuntimeException e) {
            release(held, e);
            throw e;
        }
        if (launched) {
            held.release();
            return Optional.empty();
        }
        return Optional.of(launch(held, command));
    }

    /** Starts the collection with the collect lock held; gives it back when the collection does not start. */
    private List<String> launch(CollectLock.Held held, CollectCommand command) {
        PreparedLaunch prepared;
        try {
            journal.failRunning();
            prepared = preparation.prepare(command, clock.instant());
        } catch (RuntimeException e) {
            release(held, e);
            throw e;
        }
        new CollectLaunch(held, prepared, executor).start();
        return prepared.runIds();
    }

    /** Gives the lock back after {@code cause}; a failure to do so is added to it. */
    private static void release(CollectLock.Held held, RuntimeException cause) {
        try {
            held.release();
        } catch (RuntimeException releaseFailure) {
            cause.addSuppressed(releaseFailure);
        }
    }
}
