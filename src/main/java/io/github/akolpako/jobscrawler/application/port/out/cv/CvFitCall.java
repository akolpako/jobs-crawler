package io.github.akolpako.jobscrawler.application.port.out.cv;

import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCorrection;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelTarget;
import io.github.akolpako.jobscrawler.domain.cv.CvFinding;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.util.List;
import java.util.Objects;

/**
 * One call for the recommendations on the CV for one vacancy.
 *
 * @param guide       how to recommend, the same text the agent reads
 * @param cvText      the text of the CV with marks in place of its contacts
 * @param vacancy     the vacancy as the model reads it, its text in the language of the original
 * @param findings    the checks against the vacancy without a model
 * @param corrections the earlier answers of this call and why each was not taken, oldest first
 */
public record CvFitCall(
        ModelTarget target,
        String guide,
        String cvText,
        FitVacancy vacancy,
        List<CvFinding> findings,
        MainLanguage language,
        List<ModelCorrection> corrections) {

    public CvFitCall {
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(guide, "guide");
        Objects.requireNonNull(cvText, "cvText");
        Objects.requireNonNull(vacancy, "vacancy");
        findings = List.copyOf(findings);
        Objects.requireNonNull(language, "language");
        corrections = List.copyOf(corrections);
    }
}
