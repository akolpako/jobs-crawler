package io.github.akolpako.jobscrawler.adapter.in.rest.tracker;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.application.port.in.company.ShownCompanies;
import io.github.akolpako.jobscrawler.application.port.in.tracker.ApplicationPage;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationReminder;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationSegment;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationStatus;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * A page of the applications: the fields of a page and what the page was built from, with numbers of all of them.
 *
 * @param segment   the key of the segment shown, {@code all} when the asked one did not hold the selected application
 * @param q         the search applied; {@code null} when there is none
 * @param selected  the id of the application the page was built around; {@code null} when none was asked or found
 * @param counts    applications in each segment by its key, regardless of the search
 * @param reminders applications of the {@code follow_up} segment by the key of their reminder today, regardless of
 *                  the search; together they are its count
 */
record ApplicationPageResponse(
        List<ApplicationResponse> items,
        int page,
        int size,
        long total,
        @KeysOf(ApplicationSegment.class) String segment,
        @Nullable String q,
        @Nullable String selected,
        @KeysOf(ApplicationSegment.class) Map<String, Long> counts,
        @KeysOf(ApplicationReminder.class) Map<String, Long> reminders,
        ApplicationMetricsResponse metrics) {

    static ApplicationPageResponse from(ApplicationPage found, LocalDate today, ShownCompanies companies) {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (ApplicationSegment segment : ApplicationSegment.values()) {
            counts.put(ApiKeys.of(segment), found.segments().getOrDefault(segment, 0L));
        }
        Map<String, Long> reminders = new LinkedHashMap<>();
        for (ApplicationReminder reminder : ApplicationReminder.values()) {
            reminders.put(ApiKeys.of(reminder), found.reminders().getOrDefault(reminder, 0L));
        }
        Map<String, Long> statuses = new LinkedHashMap<>();
        for (ApplicationStatus status : ApplicationStatus.values()) {
            statuses.put(ApiKeys.of(status), found.statuses().getOrDefault(status, 0L));
        }
        return new ApplicationPageResponse(
                found.page().items().stream()
                        .map(application -> ApplicationResponse.from(application, today, companies))
                        .toList(),
                found.page().paging().page(),
                found.page().paging().size(),
                found.page().total(),
                ApiKeys.of(found.segment()),
                found.search(),
                found.selected(),
                counts,
                reminders,
                new ApplicationMetricsResponse(found.sentThisMonth(), statuses));
    }
}
