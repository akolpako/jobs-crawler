package io.github.akolpako.jobscrawler.application.port.in.evaluation;

import io.github.akolpako.jobscrawler.domain.run.Run;
import java.util.List;
import java.util.Optional;

/**
 * Starts and stops the built-in evaluation: the server evaluates the waiting vacancies with a model of the provider of
 * the AI settings, on the user's key, one run at a time on all instances.
 */
public interface RunBuiltInEvaluationUseCase {

    /**
     * Stores a run and starts it in the background; the run chooses its models there, before its first batch.
     *
     * @return the id of the run
     * @throws io.github.akolpako.jobscrawler.domain.shared.InvalidValueException when the provider has no key, or a
     *     model chosen by hand has no price while the run has a limit by money
     * @throws io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException when nothing waits for the
     *     evaluation
     * @throws EvaluationRunningException when a run goes or its lock is held
     */
    String start();

    /**
     * Asks a running run to stop; it ends after the call to the provider in progress.
     *
     * @return the run with the request; empty when there is no run of the built-in evaluation {@code runId}
     * @throws io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException when the run is over
     */
    Optional<Run> stop(String runId);

    /** The vacancies the runs pass over now, latest refusal first; {@link BuiltInStatus#skipped()} counts them. */
    List<SkippedVacancy> skippedVacancies();

    /**
     * Lets the next run take the skipped vacancies again; the records of the runs that gave up on them stay.
     *
     * @throws io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException while a run goes
     */
    void resetSkipped();

    /**
     * {@link #resetSkipped()} for one vacancy: the others stay skipped.
     *
     * @throws io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException when there is no
     *     vacancy {@code vacancyId}
     * @throws io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException while a run goes, or when the
     *     vacancy is not one of {@link #skippedVacancies()}
     */
    void resetSkipped(String vacancyId);

    /** Whether a run goes or could start now, for the button of the pipeline. */
    BuiltInStatus status();

    /**
     * {@link #status()} by the activity of the stages the caller has read already, so it is not read twice.
     *
     * @param activity what {@link EvaluateUseCase#activity()} gave
     */
    BuiltInStatus status(List<EvaluationActivity> activity);

    /**
     * Ends the runs a stopped server left going, when no instance holds the lock of the evaluation.
     *
     * @return how many it ended
     */
    int failInterruptedRuns();
}
