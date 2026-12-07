package io.github.akolpako.jobscrawler.adapter.in.rest.evaluation;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.SkippedVacancy;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * A vacancy the built-in evaluation passes over.
 *
 * @param company   {@code null} when the posting hides the employer
 * @param stage     filter or rating
 * @param reason    in English, the last refusal of the server or what was wrong with the model's answer
 * @param runId     the latest run that gave up on it
 * @param refusedAt the start of that run
 */
record SkippedVacancyResponse(
        String vacancyId,
        String title,
        @Nullable String company,
        @KeysOf(RunStage.class) String stage,
        String reason,
        String runId,
        Instant refusedAt) {

    static SkippedVacancyResponse from(SkippedVacancy skipped) {
        return new SkippedVacancyResponse(
                skipped.vacancyId(),
                skipped.title(),
                skipped.company(),
                ApiKeys.of(skipped.stage()),
                skipped.reason(),
                skipped.runId(),
                skipped.refusedAt());
    }
}
