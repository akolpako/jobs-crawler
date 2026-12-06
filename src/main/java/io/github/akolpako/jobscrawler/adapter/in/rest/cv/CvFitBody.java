package io.github.akolpako.jobscrawler.adapter.in.rest.cv;

import io.github.akolpako.jobscrawler.application.port.in.cv.CvFit;
import java.util.List;

/**
 * How the CV meets a vacancy.
 *
 * @param cv       whether a CV is uploaded; without one {@code findings} is empty
 * @param findings {@code keywords}, {@code language_match} and {@code headline}
 */
record CvFitBody(boolean cv, List<CvFindingBody> findings) {

    static CvFitBody from(CvFit fit) {
        return new CvFitBody(
                fit.cv(), fit.findings().stream().map(CvFindingBody::from).toList());
    }
}
