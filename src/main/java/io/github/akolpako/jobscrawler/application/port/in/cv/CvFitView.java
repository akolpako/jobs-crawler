package io.github.akolpako.jobscrawler.application.port.in.cv;

import io.github.akolpako.jobscrawler.domain.cv.advice.CvFitAdvice;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.math.BigDecimal;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * The recommendations on the CV for one vacancy and the call for them.
 *
 * @param fit     {@code null} while none are stored for the CV as it is
 * @param costUsd of the call that wrote the stored ones; {@code null} when the agent wrote them or a price is unknown
 * @param provider of the call going or failed, else of the call that wrote the stored ones; {@code null} without
 *     such a call
 */
public record CvFitView(
        AdviceProgress progress,
        @Nullable CvFitAdvice fit,
        @Nullable BigDecimal costUsd,
        @Nullable ProviderKind provider) {

    public CvFitView {
        Objects.requireNonNull(progress, "progress");
    }
}
