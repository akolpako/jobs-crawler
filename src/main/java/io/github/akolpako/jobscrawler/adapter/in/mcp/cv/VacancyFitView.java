package io.github.akolpako.jobscrawler.adapter.in.mcp.cv;

import io.github.akolpako.jobscrawler.application.port.in.cv.AdviceProgress;
import io.github.akolpako.jobscrawler.domain.cv.CvFinding;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * How the CV meets one vacancy.
 *
 * @param findings   the checks against the vacancy without a model
 * @param fitRunning whether the server's own call writes the recommendations for it right now
 * @param fit        {@code null} while none are stored for the CV as it is
 */
record VacancyFitView(
        String vacancyId,
        List<FindingView> findings,
        boolean fitRunning,
        @Nullable CvFitAdviceView fit) {

    static VacancyFitView from(
            String vacancyId,
            List<CvFinding> findings,
            @Nullable AdviceProgress progress,
            @Nullable CvFitAdviceView fit) {
        return new VacancyFitView(
                vacancyId,
                findings.stream().map(FindingView::from).toList(),
                progress instanceof AdviceProgress.Running,
                fit);
    }
}
