package io.github.akolpako.jobscrawler.application.port.out.evaluation;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.Batch;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationStage;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * One call for the ratings of the vacancies of a rating batch.
 *
 * @param guide       how to rate, the same text the agent reads
 * @param batch       the vacancies to rate, their companies with what their briefs found, and the criteria
 * @param today       the day a red flag of a company is recent or not on
 * @param duplicates  the earlier vacancies those of the batch may repeat, for the check of duplicates by meaning; the
 *                    agent reads them with a call of its own
 * @param corrections the earlier answers of this call and why each was not taken, oldest first
 */
public record RatingCall(
        ModelTarget target,
        String guide,
        MainLanguage language,
        Batch batch,
        LocalDate today,
        List<Vacancy> duplicates,
        List<ModelCorrection> corrections) {

    public RatingCall {
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(guide, "guide");
        Objects.requireNonNull(language, "language");
        Objects.requireNonNull(batch, "batch");
        Objects.requireNonNull(today, "today");
        if (batch.stage() != EvaluationStage.RATING) {
            throw new IllegalArgumentException("A rating call takes a rating batch, not " + batch.stage());
        }
        duplicates = List.copyOf(duplicates);
        corrections = List.copyOf(corrections);
    }
}
