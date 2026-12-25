package io.github.akolpako.jobscrawler.adapter.in.rest.cv;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.application.port.in.cv.CvReviewView;
import io.github.akolpako.jobscrawler.domain.cv.advice.AdviceAuthor;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvReview;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The general recommendations on the CV. The fields of the stored ones are {@code null} while none are stored.
 *
 * @param runId   of the call going or failed, else of the call that wrote the stored ones; {@code null} when the
 *                agent wrote them or there are none
 * @param provider of the call of {@code runId}
 * @param costUsd of the call that wrote the stored ones; {@code null} when the agent did or a price is unknown
 * @param reason  why the latest call failed; only with {@code failed}
 */
record CvReviewBody(
        @KeysOf(AdviceState.class) String state,
        @Nullable String runId,
        @Nullable Instant at,
        @KeysOf(AdviceAuthor.class) @Nullable String by,
        @Nullable String model,
        @KeysOf(ProviderKind.class) @Nullable String provider,
        @Nullable BigDecimal costUsd,
        @KeysOf(StopReason.class) @Nullable String reason,
        List<CvRecommendationBody> recommendations) {

    static CvReviewBody from(CvReviewView view) {
        CvReview review = view.review();
        AdviceStatus status = AdviceStatus.of(view.progress(), review != null, review == null ? null : review.runId());
        return new CvReviewBody(
                ApiKeys.of(status.state()),
                status.runId(),
                review == null ? null : review.at(),
                review == null ? null : ApiKeys.of(review.by()),
                review == null ? null : review.model(),
                ApiKeys.ofNullable(view.provider()),
                view.costUsd(),
                status.reason(),
                review == null
                        ? List.of()
                        : review.recommendations().stream()
                                .map(CvRecommendationBody::from)
                                .toList());
    }
}
