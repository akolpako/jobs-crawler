package io.github.akolpako.jobscrawler.application.port.out.cv;

import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCorrection;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelTarget;
import io.github.akolpako.jobscrawler.domain.cv.CvFinding;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.util.List;
import java.util.Objects;

/**
 * One call for the general recommendations on the CV.
 *
 * @param guide       how to recommend, the same text the agent reads
 * @param cvText      the text of the CV with marks in place of its contacts
 * @param findings    the checks without a model, which the model explains rather than repeats
 * @param corrections the earlier answers of this call and why each was not taken, oldest first
 */
public record CvReviewCall(
        ModelTarget target,
        String guide,
        String cvText,
        List<CvFinding> findings,
        MainLanguage language,
        List<ModelCorrection> corrections) {

    public CvReviewCall {
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(guide, "guide");
        Objects.requireNonNull(cvText, "cvText");
        findings = List.copyOf(findings);
        Objects.requireNonNull(language, "language");
        corrections = List.copyOf(corrections);
    }
}
