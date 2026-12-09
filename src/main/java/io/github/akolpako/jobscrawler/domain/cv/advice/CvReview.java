package io.github.akolpako.jobscrawler.domain.cv.advice;

import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * The general recommendations on one upload of the CV.
 *
 * @param model the model that wrote them, as the server chose it or the agent named it
 * @param runId the call that wrote them; {@code null} when the agent did
 */
public record CvReview(
        Instant at,
        AdviceAuthor by,
        String model,
        MainLanguage language,
        @Nullable String runId,
        List<CvRecommendation> recommendations) {

    public CvReview {
        Objects.requireNonNull(at, "at");
        Objects.requireNonNull(by, "by");
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(language, "language");
        recommendations = List.copyOf(recommendations);
    }
}
