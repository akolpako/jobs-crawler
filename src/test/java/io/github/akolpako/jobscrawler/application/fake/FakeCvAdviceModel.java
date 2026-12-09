package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.cv.CvAdviceModel;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvFitCall;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvFitReply;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvReviewCall;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvReviewReply;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderException;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvRecommendation;
import io.github.akolpako.jobscrawler.domain.cv.advice.FitKeyword;
import io.github.akolpako.jobscrawler.domain.cv.advice.FitRecommendation;
import io.github.akolpako.jobscrawler.domain.fixture.CvRecommendationFixture;
import io.github.akolpako.jobscrawler.domain.fixture.FitKeywordFixture;
import io.github.akolpako.jobscrawler.domain.fixture.FitRecommendationFixture;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.Function;

/**
 * A model of CV advice that answers each call by the next step of its script, and once the script is used up with
 * {@link CvRecommendationFixture} or, for a vacancy, {@link FitKeywordFixture} and {@link FitRecommendationFixture};
 * it records every call it got. Every answer uses {@link #USAGE}.
 */
public final class FakeCvAdviceModel implements CvAdviceModel {

    /** What each call uses. */
    public static final TokenUsage USAGE = new TokenUsage(8_000, 1_500, 0, 0, 0);

    private final Deque<Function<CvReviewCall, CvReviewReply>> reviewScript = new ArrayDeque<>();
    private final List<CvReviewCall> reviewCalls = new ArrayList<>();
    private final Deque<Function<CvFitCall, CvFitReply>> fitScript = new ArrayDeque<>();
    private final List<CvFitCall> fitCalls = new ArrayList<>();

    /** Answers the next call for general recommendations so. */
    public FakeCvAdviceModel thenReviews(Function<CvReviewCall, CvReviewReply> reply) {
        reviewScript.add(reply);
        return this;
    }

    /** Answers the next call for general recommendations with these. */
    public FakeCvAdviceModel thenRecommends(CvRecommendation... recommendations) {
        return thenReviews(call -> reviewed(List.of(recommendations)));
    }

    /** Fails the next call for general recommendations as the provider would. */
    public FakeCvAdviceModel thenReviewFails(ProviderFailure failure) {
        return thenReviews(call -> {
            throw new ProviderException(failure, "Anthropic answered with " + failure);
        });
    }

    /** Answers the next call for a vacancy so. */
    public FakeCvAdviceModel thenFits(Function<CvFitCall, CvFitReply> reply) {
        fitScript.add(reply);
        return this;
    }

    /** Answers the next call for a vacancy with these. */
    public FakeCvAdviceModel thenFits(List<FitKeyword> keywords, List<FitRecommendation> recommendations) {
        return thenFits(call -> new CvFitReply.Answered(keywords, recommendations, USAGE, "fit"));
    }

    public List<CvReviewCall> reviewCalls() {
        return List.copyOf(reviewCalls);
    }

    public List<CvFitCall> fitCalls() {
        return List.copyOf(fitCalls);
    }

    @Override
    public CvReviewReply review(CvReviewCall call) {
        reviewCalls.add(call);
        Function<CvReviewCall, CvReviewReply> next = reviewScript.poll();
        return next == null ? reviewed(List.of(CvRecommendationFixture.create().build())) : next.apply(call);
    }

    @Override
    public CvFitReply fit(CvFitCall call) {
        fitCalls.add(call);
        Function<CvFitCall, CvFitReply> next = fitScript.poll();
        return next == null
                ? new CvFitReply.Answered(
                        List.of(FitKeywordFixture.create().build()),
                        List.of(FitRecommendationFixture.create().build()),
                        USAGE,
                        "fit")
                : next.apply(call);
    }

    public static CvReviewReply reviewed(List<CvRecommendation> recommendations) {
        return new CvReviewReply.Answered(recommendations, USAGE, "review " + recommendations.size());
    }

    public static CvReviewReply malformedReview(String problem) {
        return new CvReviewReply.Malformed(problem, USAGE, "a text without the tool call");
    }
}
