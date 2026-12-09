package io.github.akolpako.jobscrawler.application.port.in.cv;

import io.github.akolpako.jobscrawler.domain.cv.CvFinding;
import java.util.List;

/**
 * How the CV meets a vacancy.
 *
 * @param cv       whether a CV is uploaded; without one there are no findings
 * @param text     whether a parser reads text of the CV; without it there are no findings either
 * @param findings the checks against the vacancy that need no model
 */
public record CvFit(boolean cv, boolean text, List<CvFinding> findings) {

    public CvFit {
        findings = List.copyOf(findings);
    }
}
