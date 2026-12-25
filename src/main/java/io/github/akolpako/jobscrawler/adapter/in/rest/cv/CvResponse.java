package io.github.akolpako.jobscrawler.adapter.in.rest.cv;

import io.github.akolpako.jobscrawler.application.port.in.cv.AdviseCvUseCase;
import io.github.akolpako.jobscrawler.application.port.in.cv.CheckCvUseCase;
import io.github.akolpako.jobscrawler.application.port.in.cv.ReviewedCv;
import io.github.akolpako.jobscrawler.domain.cv.Cv;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * @param cv     {@code null} while no CV is uploaded
 * @param advice whether the server can call a model for recommendations now
 */
record CvResponse(@Nullable CvBody cv, CvAdviceBody advice) {

    /** Reads the CV through the advice, which reads the call for the recommendations before the CV that holds them. */
    static CvResponse of(CheckCvUseCase checks, AdviseCvUseCase advice) {
        Optional<ReviewedCv> reviewed = advice.reviewed();
        Cv stored = reviewed.map(ReviewedCv::cv).orElse(null);
        return new CvResponse(
                reviewed.map(read -> CvBody.from(read.cv(), checks.findings(read.cv()), read.review()))
                        .orElse(null),
                CvAdviceBody.from(advice.availability(AiTask.CV_REVIEW, stored)));
    }
}
