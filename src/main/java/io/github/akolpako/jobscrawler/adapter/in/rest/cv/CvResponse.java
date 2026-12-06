package io.github.akolpako.jobscrawler.adapter.in.rest.cv;

import io.github.akolpako.jobscrawler.application.port.in.cv.AdviseCvUseCase;
import io.github.akolpako.jobscrawler.application.port.in.cv.CheckCvUseCase;
import io.github.akolpako.jobscrawler.domain.cv.Cv;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * @param cv     {@code null} while no CV is uploaded
 * @param advice whether the server can call a model for recommendations now
 */
record CvResponse(@Nullable CvBody cv, CvAdviceBody advice) {

    static CvResponse of(Optional<Cv> cv, CheckCvUseCase checks, AdviseCvUseCase advice) {
        Cv stored = cv.orElse(null);
        return new CvResponse(
                stored == null ? null : CvBody.from(stored, checks.findings(stored), advice.review(stored)),
                CvAdviceBody.from(advice.availability(stored)));
    }
}
