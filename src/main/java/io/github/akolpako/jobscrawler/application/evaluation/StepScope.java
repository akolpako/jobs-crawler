package io.github.akolpako.jobscrawler.application.evaluation;

import java.util.Objects;
import java.util.Set;

/**
 * What a step of a run of the built-in evaluation shares with the run.
 *
 * @param excluded the vacancies runs gave up on with the active criteria; the step adds those it gives up on
 * @param passed   the vacancies the filter of the run passed
 */
record StepScope(Set<String> excluded, PassedInRun passed) {

    StepScope {
        Objects.requireNonNull(excluded, "excluded");
        Objects.requireNonNull(passed, "passed");
    }
}
