package io.github.akolpako.jobscrawler.adapter.in.rest.cv;

import io.github.akolpako.jobscrawler.domain.cv.Cv;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/** @param cv {@code null} while no CV is uploaded */
record CvResponse(@Nullable CvBody cv) {

    static CvResponse of(Optional<Cv> cv) {
        return new CvResponse(cv.map(CvBody::from).orElse(null));
    }
}
