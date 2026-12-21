package io.github.akolpako.jobscrawler.application.tracker;

import io.github.akolpako.jobscrawler.application.port.in.tracker.ApplicationAnchor;
import io.github.akolpako.jobscrawler.application.port.in.tracker.ApplicationPage;
import io.github.akolpako.jobscrawler.application.port.in.tracker.ApplicationQuery;
import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.application.port.out.shared.ResultPage;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.tracker.Application;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationReminder;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationSegment;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationStatus;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Cuts a page out of all the applications, read at once: the segments depend on the day and the last event, which a
 * query to the store cannot see without fields derived from them, and a user has hundreds of applications at most.
 */
final class ApplicationPages {

    private ApplicationPages() {}

    /**
     * @param all newest first, as the repository returns them
     * @param companies the stored companies, to find an application by the name or an alias of its company
     */
    static ApplicationPage of(List<Application> all, List<Company> companies, ApplicationQuery query, LocalDate today) {
        Optional<Application> anchor = anchorOf(all, query.around());
        ApplicationSegment segment = query.segment();
        String search = query.search();
        Set<String> named = ApplicationQuery.companiesNamed(companies, search);
        if (anchor.isPresent() && !segment.includes(anchor.get(), today)) {
            segment = ApplicationSegment.ALL;
        }
        if (anchor.isPresent() && !ApplicationQuery.finds(anchor.get(), search, named)) {
            search = null;
        }
        ApplicationSegment shown = segment;
        String found = search;
        List<Application> listed = all.stream()
                .filter(application -> shown.includes(application, today))
                .filter(application -> ApplicationQuery.finds(application, found, named))
                .toList();
        Paging paging = anchor.map(application ->
                        pageOf(listed, application, query.paging().size()))
                .orElse(query.paging());
        ResultPage<Application> page = new ResultPage<>(slice(listed, paging), paging, listed.size());
        String selected = anchor.map(Application::id).orElse(null);
        return new ApplicationPage(
                page,
                shown,
                found,
                selected,
                segments(all, today),
                reminders(all, today),
                ApplicationTally.sentThisMonth(all, today),
                statuses(all));
    }

    private static Optional<Application> anchorOf(List<Application> all, @Nullable ApplicationAnchor around) {
        if (around == null) {
            return Optional.empty();
        }
        return all.stream().filter(around::marks).findFirst();
    }

    private static Paging pageOf(List<Application> listed, Application anchor, int size) {
        return new Paging(listed.indexOf(anchor) / size, size);
    }

    private static List<Application> slice(List<Application> listed, Paging paging) {
        long from = Math.min(paging.offset(), listed.size());
        long to = Math.min(from + paging.size(), listed.size());
        return listed.subList((int) from, (int) to);
    }

    private static Map<ApplicationSegment, Long> segments(List<Application> all, LocalDate today) {
        Map<ApplicationSegment, Long> counts = new EnumMap<>(ApplicationSegment.class);
        for (ApplicationSegment segment : ApplicationSegment.values()) {
            counts.put(
                    segment,
                    all.stream()
                            .filter(application -> segment.includes(application, today))
                            .count());
        }
        return counts;
    }

    private static Map<ApplicationReminder, Long> reminders(List<Application> all, LocalDate today) {
        Map<ApplicationReminder, Long> counts = new EnumMap<>(ApplicationReminder.class);
        for (ApplicationReminder reminder : ApplicationReminder.values()) {
            counts.put(
                    reminder,
                    all.stream()
                            .filter(application -> application
                                    .reminder(today)
                                    .filter(reminder::equals)
                                    .isPresent())
                            .count());
        }
        return counts;
    }

    private static Map<ApplicationStatus, Long> statuses(List<Application> all) {
        Map<ApplicationStatus, Long> counts = new EnumMap<>(ApplicationStatus.class);
        for (ApplicationStatus status : ApplicationStatus.values()) {
            counts.put(
                    status,
                    all.stream()
                            .filter(application -> application.status() == status)
                            .count());
        }
        return counts;
    }
}
