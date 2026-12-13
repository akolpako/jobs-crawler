package io.github.akolpako.jobscrawler.application.port.in.tracker;

import io.github.akolpako.jobscrawler.application.port.out.shared.ResultPage;
import io.github.akolpako.jobscrawler.domain.tracker.Application;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationReminder;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationSegment;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationStatus;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A page of the applications with the numbers of all of them.
 *
 * @param segment       the segment the page was built from: {@code all} when the anchor is outside the one asked
 * @param search        the search the page was built with: {@code null} when there is none or the anchor is outside it
 * @param selected      the id of the anchor; {@code null} without one or when no application matches it
 * @param segments      applications in each segment, regardless of the search
 * @param reminders     applications of the follow-up segment by what they ask for today, regardless of the search
 * @param sentThisMonth applications sent in the current month of the pipeline
 * @param statuses      applications in each status, regardless of the search
 */
public record ApplicationPage(
        ResultPage<Application> page,
        ApplicationSegment segment,
        @Nullable String search,
        @Nullable String selected,
        Map<ApplicationSegment, Long> segments,
        Map<ApplicationReminder, Long> reminders,
        int sentThisMonth,
        Map<ApplicationStatus, Long> statuses) {

    public ApplicationPage {
        Objects.requireNonNull(page, "page");
        Objects.requireNonNull(segment, "segment");
        segments = Map.copyOf(segments);
        reminders = Map.copyOf(reminders);
        statuses = Map.copyOf(statuses);
    }
}
