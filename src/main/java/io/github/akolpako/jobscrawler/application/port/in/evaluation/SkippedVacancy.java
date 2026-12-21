package io.github.akolpako.jobscrawler.application.port.in.evaluation;

import io.github.akolpako.jobscrawler.domain.run.RunStage;
import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A vacancy the built-in evaluation passes over because one of its recent runs gave up on it, while it still waits in
 * the queue of its stage.
 *
 * @param companyId {@code null} while the vacancy is linked to no stored company
 * @param company   the name the site gave; {@code null} when the source does not give one
 * @param stage     {@link RunStage#FILTER} or {@link RunStage#RATING}
 * @param reason    English, the last refusal of the server or what was wrong with the model's answer
 * @param runId     the latest run that gave up on it
 * @param refusedAt the start of that run
 */
public record SkippedVacancy(
        String vacancyId,
        String title,
        @Nullable String companyId,
        @Nullable String company,
        RunStage stage,
        String reason,
        String runId,
        Instant refusedAt) {

    public SkippedVacancy {
        Objects.requireNonNull(vacancyId, "vacancyId");
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(stage, "stage");
        Objects.requireNonNull(reason, "reason");
        Objects.requireNonNull(runId, "runId");
        Objects.requireNonNull(refusedAt, "refusedAt");
    }
}
