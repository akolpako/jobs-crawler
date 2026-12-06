package io.github.akolpako.jobscrawler.adapter.out.model;

import io.github.akolpako.jobscrawler.application.port.out.cv.CvFitCall;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvReviewCall;
import io.github.akolpako.jobscrawler.domain.cv.CvFinding;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.json.JsonMapper;

/**
 * The texts of a call for CV advice: the CV for the cached system block, and the findings, the language and, for a
 * vacancy, the vacancy for the message.
 */
final class CvAdvicePrompt {

    private CvAdvicePrompt() {}

    static String cv(String text) {
        return "The text of the CV, as a parser reads it:\n<cv>\n" + text + "\n</cv>";
    }

    static String review(CvReviewCall call, JsonMapper json) {
        return "The user's main language: " + call.language().key()
                + ". The findings of the checks without a model:\n"
                + json.writeValueAsString(findings(call.findings()))
                + "\n\nGive your recommendations on the CV and call " + ModelCvAdvice.SUBMIT_CV_REVIEW + ".";
    }

    static String fit(CvFitCall call, JsonMapper json) {
        return "The user's main language: " + call.language().key() + ". The vacancy:\n"
                + json.writeValueAsString(new VacancyJson(
                        call.vacancy().role(),
                        call.vacancy().company(),
                        call.vacancy().city()))
                + "\n<vacancy>\n" + call.vacancy().text() + "\n</vacancy>\n"
                + "The findings of the checks against the vacancy without a model:\n"
                + json.writeValueAsString(findings(call.findings()))
                + "\n\nGive the keywords and your recommendations and call " + ModelCvAdvice.SUBMIT_CV_FIT + ".";
    }

    private static List<FindingJson> findings(List<CvFinding> findings) {
        return findings.stream()
                .map(finding -> new FindingJson(
                        finding.key().name().toLowerCase(Locale.ROOT),
                        finding.severity().name().toLowerCase(Locale.ROOT),
                        finding))
                .toList();
    }

    private record FindingJson(String key, String severity, CvFinding details) {}

    private record VacancyJson(
            String role, @Nullable String company, @Nullable String city) {}
}
