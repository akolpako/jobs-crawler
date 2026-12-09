package io.github.akolpako.jobscrawler.domain.fixture;

import io.github.akolpako.jobscrawler.domain.cv.advice.AdviceAuthor;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvFitAdvice;
import io.github.akolpako.jobscrawler.domain.cv.advice.FitKeyword;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Recommendations on the CV {@link CvFixture#CV_ID} for vacancy {@code vacancy-1}, written by Sonnet 5.5 in English
 * in run {@code run-2}: one keyword and one recommendation; not stored yet unless a version is set.
 */
public final class CvFitAdviceFixture {

    public static final Instant AT = Instant.parse("2026-12-01T09:10:00Z");

    private String vacancyId = "vacancy-1";
    private String cvId = CvFixture.CV_ID;
    private Instant at = AT;
    private AdviceAuthor by = AdviceAuthor.BUILT_IN;
    private @Nullable String runId = "run-2";
    private @Nullable Long version;
    private List<FitKeyword> keywords = List.of(FitKeywordFixture.create().build());

    private CvFitAdviceFixture() {}

    public static CvFitAdviceFixture create() {
        return new CvFitAdviceFixture();
    }

    public CvFitAdviceFixture withVacancyId(String vacancyId) {
        this.vacancyId = vacancyId;
        return this;
    }

    public CvFitAdviceFixture withCvId(String cvId) {
        this.cvId = cvId;
        return this;
    }

    public CvFitAdviceFixture withAt(Instant at) {
        this.at = at;
        return this;
    }

    public CvFitAdviceFixture withRunId(String runId) {
        this.runId = runId;
        return this;
    }

    public CvFitAdviceFixture withKeywords(FitKeyword... keywords) {
        this.keywords = List.of(keywords);
        return this;
    }

    /** Written by the agent, without a run. */
    public CvFitAdviceFixture byAgent() {
        this.by = AdviceAuthor.AGENT;
        this.runId = null;
        return this;
    }

    /** As a repository returns it. */
    public CvFitAdviceFixture withVersion(long version) {
        this.version = version;
        return this;
    }

    public CvFitAdvice build() {
        return new CvFitAdvice(
                vacancyId,
                cvId,
                at,
                by,
                "claude-sonnet-5-5",
                MainLanguage.EN,
                runId,
                keywords,
                List.of(FitRecommendationFixture.create().build()),
                version);
    }
}
