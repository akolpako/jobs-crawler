package io.github.akolpako.jobscrawler.adapter.in.rest.cv;

import io.github.akolpako.jobscrawler.application.port.in.cv.AdviceAvailability;
import io.github.akolpako.jobscrawler.application.port.in.cv.CvFit;
import io.github.akolpako.jobscrawler.application.port.in.cv.CvFitView;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * How the CV meets a vacancy.
 *
 * @param cv       whether a CV is uploaded; without one {@code findings} is empty and {@code fit} {@code null}
 * @param text     whether a parser reads text of the CV; without it {@code findings} is empty
 * @param findings {@code keywords}, {@code language_match} and {@code headline}
 * @param fit      the recommendations of a model or the agent for the vacancy and where their call stands
 * @param advice   whether the server can call a model for them now
 */
record CvFitBody(
        boolean cv,
        boolean text,
        List<CvFindingBody> findings,
        @Nullable CvFitAdviceBody fit,
        CvAdviceBody advice) {

    static CvFitBody from(CvFit fit, Optional<CvFitView> advised, AdviceAvailability availability) {
        return new CvFitBody(
                fit.cv(),
                fit.text(),
                fit.findings().stream().map(CvFindingBody::from).toList(),
                advised.map(CvFitAdviceBody::from).orElse(null),
                CvAdviceBody.from(availability));
    }
}
