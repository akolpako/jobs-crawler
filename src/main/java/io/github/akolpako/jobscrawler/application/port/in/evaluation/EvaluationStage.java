package io.github.akolpako.jobscrawler.application.port.in.evaluation;

import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;

/** A stage of the evaluation the agent runs. */
public enum EvaluationStage {
    /** The hard filters: takes {@code fetched} vacancies. */
    FILTER(VacancyStatus.FETCHED, RunStage.FILTER),
    /** The rating: takes {@code passed} vacancies. */
    RATING(VacancyStatus.PASSED, RunStage.RATING);

    private final VacancyStatus queue;
    private final RunStage runStage;

    EvaluationStage(VacancyStatus queue, RunStage runStage) {
        this.queue = queue;
        this.runStage = runStage;
    }

    /** The status of the vacancies waiting for this stage. */
    public VacancyStatus queue() {
        return queue;
    }

    /** The stage of its runs in the journal. */
    public RunStage runStage() {
        return runStage;
    }
}
