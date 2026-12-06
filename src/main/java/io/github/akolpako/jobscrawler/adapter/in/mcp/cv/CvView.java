package io.github.akolpako.jobscrawler.adapter.in.mcp.cv;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpKeys;
import io.github.akolpako.jobscrawler.application.port.in.cv.AdviceProgress;
import io.github.akolpako.jobscrawler.application.port.in.cv.CvReviewView;
import io.github.akolpako.jobscrawler.domain.cv.Cv;
import io.github.akolpako.jobscrawler.domain.cv.CvFinding;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The CV without its file: its text as the server read it, with the contacts, and what the checks and the stored
 * recommendations say of it.
 *
 * @param pages         {@code null} for a .docx, which has no pages
 * @param mainLanguage  the user's main language: the guide's {@code language}, in which problems and suggestions
 *                      are written
 * @param cvLanguage    the language the CV is written in, {@code null} when the server cannot tell it
 * @param reviewRunning whether the server's own call writes the general recommendations right now
 * @param review        {@code null} while none are stored for this upload
 */
record CvView(
        String mainLanguage,
        String fileName,
        String format,
        @Nullable Integer pages,
        int words,
        @Nullable String cvLanguage,
        Instant uploadedAt,
        String text,
        List<FindingView> findings,
        boolean reviewRunning,
        @Nullable CvRecommendationsView review) {

    static CvView from(MainLanguage mainLanguage, Cv cv, List<CvFinding> findings, CvReviewView review) {
        var stored = review.review();
        return new CvView(
                mainLanguage.key(),
                cv.fileName(),
                McpKeys.of(cv.format()),
                cv.extract().pages(),
                cv.extract().words(),
                cv.extract().language(),
                cv.uploadedAt(),
                cv.extract().text(),
                findings.stream().map(FindingView::from).toList(),
                review.progress() instanceof AdviceProgress.Running,
                stored == null ? null : CvRecommendationsView.from(stored));
    }
}
