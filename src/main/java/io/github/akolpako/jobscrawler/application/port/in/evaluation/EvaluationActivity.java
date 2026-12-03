package io.github.akolpako.jobscrawler.application.port.in.evaluation;

import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * What the agent does at one evaluation stage now. The evaluation runs while a lease is live.
 *
 * @param waiting         vacancies in the stage's queue, leased ones included
 * @param leased          of them, those a live lease holds
 * @param lastSubmittedAt the last submission to the stage, in the latest run that had one, even when a newer run is
 *                        open without submissions; {@code null} when nobody ever submitted to the stage
 * @param openRunId       the stage's running record; {@code null} when there is none
 */
public record EvaluationActivity(
        EvaluationStage stage,
        int waiting,
        int leased,
        @Nullable Instant lastSubmittedAt,
        @Nullable String openRunId) {

    public EvaluationActivity {
        Objects.requireNonNull(stage, "stage");
    }

    /** Whether the agent holds a batch of the stage now. */
    public boolean running() {
        return leased > 0;
    }
}
