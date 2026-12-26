package io.github.akolpako.jobscrawler.adapter.in.rest.cv;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.application.port.in.cv.CvFitView;
import io.github.akolpako.jobscrawler.domain.cv.advice.AdviceAuthor;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvFitAdvice;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The recommendations on the CV for a vacancy. The fields of the stored ones are {@code null} while none are stored
 * for the CV as it is.
 *
 * @param runId   of the call going or failed, else of the call that wrote the stored ones; {@code null} when the
 *                agent wrote them or there are none
 * @param provider of the call of {@code runId}
 * @param costUsd of the call that wrote the stored ones; {@code null} when the agent did or a price is unknown
 * @param reason  why the latest call failed; only with {@code failed}
 */
record CvFitAdviceBody(
        @KeysOf(AdviceState.class) String state,
        @Nullable String runId,
        @Nullable Instant at,
        @KeysOf(AdviceAuthor.class) @Nullable String by,
        @Nullable String model,
        @KeysOf(ProviderKind.class) @Nullable String provider,
        @Nullable BigDecimal costUsd,
        @KeysOf(StopReason.class) @Nullable String reason,
        List<FitKeywordBody> keywords,
        List<FitRecommendationBody> recommendations) {

    static CvFitAdviceBody from(CvFitView view) {
        CvFitAdvice fit = view.fit();
        AdviceStatus status = AdviceStatus.of(view.progress(), fit != null, fit == null ? null : fit.runId());
        return new CvFitAdviceBody(
                ApiKeys.of(status.state()),
                status.runId(),
                fit == null ? null : fit.at(),
                fit == null ? null : ApiKeys.of(fit.by()),
                fit == null ? null : fit.model(),
                ApiKeys.ofNullable(view.provider()),
                view.costUsd(),
                status.reason(),
                fit == null
                        ? List.of()
                        : fit.keywords().stream().map(FitKeywordBody::from).toList(),
                fit == null
                        ? List.of()
                        : fit.recommendations().stream()
                                .map(FitRecommendationBody::from)
                                .toList());
    }
}
