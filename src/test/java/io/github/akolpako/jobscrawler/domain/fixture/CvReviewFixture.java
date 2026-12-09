package io.github.akolpako.jobscrawler.domain.fixture;

import io.github.akolpako.jobscrawler.domain.cv.advice.AdviceAuthor;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvReview;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** General recommendations Sonnet 5.5 wrote in English in run {@code run-1}: one of {@link CvRecommendationFixture}. */
public final class CvReviewFixture {

    public static final Instant AT = Instant.parse("2026-12-01T09:05:00Z");

    private Instant at = AT;
    private AdviceAuthor by = AdviceAuthor.BUILT_IN;
    private @Nullable String runId = "run-1";
    private List<CvRecommendationFixture> recommendations = List.of(CvRecommendationFixture.create());

    private CvReviewFixture() {}

    public static CvReviewFixture create() {
        return new CvReviewFixture();
    }

    public CvReviewFixture withAt(Instant at) {
        this.at = at;
        return this;
    }

    /** Written by the agent, without a run. */
    public CvReviewFixture byAgent() {
        this.by = AdviceAuthor.AGENT;
        this.runId = null;
        return this;
    }

    public CvReviewFixture withRunId(String runId) {
        this.runId = runId;
        return this;
    }

    public CvReviewFixture withRecommendations(CvRecommendationFixture... recommendations) {
        this.recommendations = List.of(recommendations);
        return this;
    }

    public CvReview build() {
        return new CvReview(
                at,
                by,
                "claude-sonnet-5-5",
                MainLanguage.EN,
                runId,
                recommendations.stream().map(CvRecommendationFixture::build).toList());
    }
}
