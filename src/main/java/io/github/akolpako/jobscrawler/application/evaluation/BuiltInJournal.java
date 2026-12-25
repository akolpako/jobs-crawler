package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.application.evaluation.calls.ModelCallRecorder;
import io.github.akolpako.jobscrawler.application.model.MeteredRuns;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCallJournal;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.RefusalResets;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.shared.OptimisticRetry;
import io.github.akolpako.jobscrawler.domain.run.FailedTask;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The records of the built-in evaluation: every change reads the run again, so a stop from another instance stays. */
public final class BuiltInJournal implements MeteredRuns {

    static final String INTERRUPTED = "The server stopped while the run was going";

    private static final Logger log = LoggerFactory.getLogger(BuiltInJournal.class);

    private final RunRepository runs;
    private final RefusalResets resets;
    private final Clock clock;
    private final ModelCallJournal calls;

    public BuiltInJournal(RunRepository runs, RefusalResets resets, Clock clock, ModelCallJournal calls) {
        this.runs = runs;
        this.resets = resets;
        this.clock = clock;
        this.calls = calls;
    }

    /** Writes the calls of one run to a model. */
    ModelCallRecorder recorder(String runId) {
        return new ModelCallRecorder(runId, calls, clock);
    }

    /** Ids of the runs of the built-in evaluation going, on any instance. */
    public List<String> runningIds() {
        return runs.findByStatus(RunStatus.RUNNING).stream()
                .filter(run -> run.stage() == RunStage.EVALUATE)
                .map(BuiltInJournal::idOf)
                .toList();
    }

    /**
     * Ends the runs left going as {@link StopReason#INTERRUPTED}. Called with the lock of the evaluation held: no run
     * goes, so they were interrupted.
     *
     * @return how many it ended
     */
    public int closeInterrupted() {
        int closed = 0;
        for (String id : runningIds()) {
            if (end(id, StopReason.INTERRUPTED, INTERRUPTED)) {
                closed++;
            }
        }
        return closed;
    }

    @Override
    public Instant now() {
        return clock.instant();
    }

    Optional<Run> latest() {
        return runs.findLatest(RunStage.EVALUATE);
    }

    Optional<Run> find(String id) {
        return runs.findById(id).filter(run -> run.stage() == RunStage.EVALUATE);
    }

    @Override
    public Run read(String id) {
        return runs.findById(id).orElseThrow(() -> new IllegalStateException("Run " + id + " is gone"));
    }

    /**
     * The vacancies the runs of the built-in evaluation gave up on at {@code stage} with the criteria of {@code
     * criteriaVersion}, each with the latest run that did: runs of the last {@link BuiltInRun#REFUSED_FOR} started
     * after the last reset of all vacancies and of that one.
     */
    Map<String, RunRefusal> refusedLately(RunStage stage, int criteriaVersion) {
        Instant window = now().minus(BuiltInRun.REFUSED_FOR);
        Optional<Instant> reset = resets.last();
        Map<String, Instant> resetAlone = resets.byVacancy();
        return runs.findStartedSince(RunStage.EVALUATE, window).stream()
                .filter(run -> reset.map(run.startedAt()::isAfter).orElse(true))
                .flatMap(run -> refusalsOf(run, stage, criteriaVersion))
                .filter(refusal -> isAfterOwnReset(refusal, resetAlone))
                .collect(Collectors.toMap(
                        refusal -> refusal.refused().vacancyId(),
                        Function.identity(),
                        (one, other) -> other.at().isAfter(one.at()) ? other : one));
    }

    private static boolean isAfterOwnReset(RunRefusal refusal, Map<String, Instant> resetAlone) {
        Instant reset = resetAlone.get(refusal.refused().vacancyId());
        return reset == null || refusal.at().isAfter(reset);
    }

    private static Stream<RunRefusal> refusalsOf(Run run, RunStage stage, int criteriaVersion) {
        return run.builtIn().stream()
                .flatMap(evaluation -> evaluation.refused().stream())
                .filter(refused -> refused.stage() == stage && refused.criteriaVersion() == criteriaVersion)
                .map(refused -> new RunRefusal(refused, idOf(run), run.startedAt()));
    }

    /** Lets the next runs take again the vacancies the runs so far gave up on; their records stay as they are. */
    void resetRefusals() {
        resets.record(now());
    }

    /** {@link #resetRefusals()} for one vacancy. */
    void resetRefusal(String vacancyId) {
        resets.record(vacancyId, now());
    }

    Run insert(Run run) {
        return runs.insert(run);
    }

    @Override
    public Run change(String id, Consumer<Run> change) {
        return OptimisticRetry.call(() -> {
            Run run = read(id);
            change.accept(run);
            return runs.update(run);
        });
    }

    /**
     * Ends the run unless it is over already.
     *
     * @param error English, for the journal; {@code null} when there is nothing to add
     * @return whether this call ended it
     */
    boolean end(String id, StopReason reason, @Nullable String error) {
        return end(id, reason, error, null);
    }

    boolean end(String id, StopReason reason, @Nullable String error, @Nullable FailedTask failed) {
        Optional<Run> ended = OptimisticRetry.call(() -> runs.findById(id)
                .filter(run -> run.status() == RunStatus.RUNNING)
                .map(run -> {
                    run.end(reason, error, clock.instant(), failed);
                    return runs.update(run);
                }));
        ended.ifPresent(this::closeSteps);
        ended.ifPresent(run -> log.info(
                "Built-in evaluation run {} ended {} ({}); errors {}",
                id,
                run.status().name().toLowerCase(Locale.ROOT),
                reason.name().toLowerCase(Locale.ROOT),
                run.errors().size()));
        return ended.isPresent();
    }

    /**
     * Ends the records of the stages the run opened, as the run ended: nothing more comes to them from it, and an
     * agent that takes a batch later opens a record of its own.
     */
    private void closeSteps(Run ended) {
        String id = idOf(ended);
        Instant at = ended.finishedAt().orElseThrow();
        for (Run step : runs.findByStatus(RunStatus.RUNNING)) {
            if (!id.equals(step.builtInRunId())) {
                continue;
            }
            try {
                OptimisticRetry.run(() -> closeStep(idOf(step), ended, at));
            } catch (ConcurrentUpdateException e) {
                // The agent's calls keep counting into the shared record; they settle it when the stage is over.
                log.warn("The record {} of a step of the built-in run {} stayed open", step.id(), id);
            }
        }
    }

    private void closeStep(String stepId, Run ended, Instant at) {
        Run step = read(stepId);
        if (step.status() != RunStatus.RUNNING) {
            return;
        }
        if (ended.status() == RunStatus.OK) {
            step.succeed(at);
        } else {
            step.fail("The built-in evaluation run " + idOf(ended) + " failed", at);
        }
        runs.update(step);
    }

    private static String idOf(Run run) {
        return Objects.requireNonNull(run.id(), "stored run has no id");
    }
}
