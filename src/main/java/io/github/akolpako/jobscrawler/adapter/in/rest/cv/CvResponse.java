package io.github.akolpako.jobscrawler.adapter.in.rest.cv;

import io.github.akolpako.jobscrawler.application.port.in.cv.CheckCvUseCase;
import io.github.akolpako.jobscrawler.domain.cv.Cv;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/** @param cv {@code null} while no CV is uploaded */
record CvResponse(@Nullable CvBody cv) {

    static CvResponse of(Optional<Cv> cv, CheckCvUseCase checks) {
        return new CvResponse(
                cv.map(stored -> CvBody.from(stored, checks.findings(stored))).orElse(null));
    }
}
