package io.github.akolpako.jobscrawler.application.port.in.cv;

import io.github.akolpako.jobscrawler.domain.cv.advice.CvReview;
import java.math.BigDecimal;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * The general recommendations on the CV and the call for them.
 *
 * @param review  {@code null} while none are stored for this upload
 * @param costUsd of the call that wrote the stored ones; {@code null} when the agent wrote them or a price is unknown
 */
public record CvReviewView(
        AdviceProgress progress,
        @Nullable CvReview review,
        @Nullable BigDecimal costUsd) {

    public CvReviewView {
        Objects.requireNonNull(progress, "progress");
    }
}
