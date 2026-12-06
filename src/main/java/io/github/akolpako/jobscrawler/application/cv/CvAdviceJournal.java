package io.github.akolpako.jobscrawler.application.cv;

import io.github.akolpako.jobscrawler.application.model.MeteredRuns;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.application.shared.OptimisticRetry;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The records of the calls for CV advice, stage {@code cv}, one target per source. */
public final class CvAdviceJournal implements MeteredRuns {

    static final String INTERRUPTED = "The server stopped while the call was going";

    private static final Logger log = LoggerFactory.getLogger(CvAdviceJournal.class);

    private final RunRepository runs;
    private final Clock clock;

    public CvAdviceJournal(RunRepository runs, Clock clock) {
        this.runs = runs;
        this.clock = clock;
    }

    @Override
    public Instant now() {
        return clock.instant();
    }

    @Override
    public Run read(String id) {
        return runs.findById(id).orElseThrow(() -> new IllegalStateException("Run " + id + " is gone"));
    }

    @Override
    public Run change(String id, Consumer<Run> change) {
        return OptimisticRetry.call(() -> {
            Run run = read(id);
            change.accept(run);
            return runs.update(run);
        });
    }

    Optional<Run> find(String id) {
        return runs.findById(id).filter(run -> run.stage() == RunStage.CV);
    }

    Run insert(Run run) {
        return runs.insert(run);
    }

    Optional<Run> latest(String target) {
        return runs.findLatest(RunStage.CV, target);
    }

    /** Ids of the calls for the target going, on any instance. */
    List<String> runningIds(String target) {
        return running().stream()
                .filter(run -> target.equals(run.source()))
                .map(CvAdviceJournal::idOf)
                .toList();
    }

    /**
     * Ends the calls of the target left going as {@link StopReason#INTERRUPTED}. Called with the lock of the target
     * held: no call of it goes, so they were interrupted.
     */
    void closeInterrupted(String target) {
        runningIds(target).forEach(id -> end(id, StopReason.INTERRUPTED, INTERRUPTED));
    }

    /**
     * Ends every call left going as {@link StopReason#INTERRUPTED}; for an import, whose records came from another
     * database.
     *
     * @return how many it ended
     */
    public int closeAllInterrupted() {
        int closed = 0;
        for (Run run : running()) {
            if (end(idOf(run), StopReason.INTERRUPTED, INTERRUPTED)) {
                closed++;
            }
        }
        return closed;
    }

    /**
     * Ends the call unless it is over already.
     *
     * @param error English, for the journal; {@code null} when there is nothing to add
     * @return whether this call ended it
     */
    boolean end(String id, StopReason reason, @Nullable String error) {
        Optional<Run> ended = OptimisticRetry.call(() -> runs.findById(id)
                .filter(run -> run.status() == RunStatus.RUNNING)
                .map(run -> {
                    run.end(reason, error, clock.instant());
                    return runs.update(run);
                }));
        ended.ifPresent(run -> log.info(
                "CV advice run {} ended {} ({}); errors {}",
                id,
                run.status().name().toLowerCase(Locale.ROOT),
                reason.name().toLowerCase(Locale.ROOT),
                run.errors().size()));
        return ended.isPresent();
    }

    private List<Run> running() {
        return runs.findByStatus(RunStatus.RUNNING).stream()
                .filter(run -> run.stage() == RunStage.CV)
                .toList();
    }

    private static String idOf(Run run) {
        return Objects.requireNonNull(run.id(), "stored run has no id");
    }
}
