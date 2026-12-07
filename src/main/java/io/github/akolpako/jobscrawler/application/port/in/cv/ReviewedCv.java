package io.github.akolpako.jobscrawler.application.port.in.cv;

import io.github.akolpako.jobscrawler.domain.cv.Cv;
import java.util.Objects;

/** The CV as it is stored, with the general recommendations it carries and where their call stands. */
public record ReviewedCv(Cv cv, CvReviewView review) {

    public ReviewedCv {
        Objects.requireNonNull(cv, "cv");
        Objects.requireNonNull(review, "review");
    }
}
