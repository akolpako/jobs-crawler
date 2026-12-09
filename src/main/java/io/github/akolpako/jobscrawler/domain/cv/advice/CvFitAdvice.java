package io.github.akolpako.jobscrawler.domain.cv.advice;

import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * The recommendations on one upload of the CV for one vacancy. Those of another {@code cvId} belong to a replaced CV
 * and are not shown.
 *
 * @param model   the model that wrote them, as the server chose it or the agent named it
 * @param runId   the call that wrote them; {@code null} when the agent did
 * @param version {@code null} before the first save
 */
public record CvFitAdvice(
        String vacancyId,
        String cvId,
        Instant at,
        AdviceAuthor by,
        String model,
        MainLanguage language,
        @Nullable String runId,
        List<FitKeyword> keywords,
        List<FitRecommendation> recommendations,
        @Nullable Long version) {

    public CvFitAdvice {
        Objects.requireNonNull(vacancyId, "vacancyId");
        Objects.requireNonNull(cvId, "cvId");
        Objects.requireNonNull(at, "at");
        Objects.requireNonNull(by, "by");
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(language, "language");
        keywords = List.copyOf(keywords);
        recommendations = List.copyOf(recommendations);
    }

    /** The same advice, as stored over the given version; {@code null} creates it. */
    public CvFitAdvice withVersion(@Nullable Long changed) {
        return new CvFitAdvice(vacancyId, cvId, at, by, model, language, runId, keywords, recommendations, changed);
    }
}
