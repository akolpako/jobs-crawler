package io.github.akolpako.jobscrawler.application.tracker;

import io.github.akolpako.jobscrawler.application.port.out.tracker.ApplicationRepository;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import io.github.akolpako.jobscrawler.domain.tracker.Application;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

/** Counts the applications sent, all of them and those of the current month of the pipeline. */
public final class ApplicationTally {

    private final ApplicationRepository applications;
    private final PipelineClock clock;

    public ApplicationTally(ApplicationRepository applications, PipelineClock clock) {
        this.applications = applications;
        this.clock = clock;
    }

    public Count count() {
        List<Application> sent = applications.findAll();
        return new Count(sent.size(), sentThisMonth(sent, clock.today()));
    }

    /** Of {@code sent}, those sent in the month of {@code today}. */
    static int sentThisMonth(List<Application> sent, LocalDate today) {
        YearMonth month = YearMonth.from(today);
        return (int) sent.stream()
                .filter(app -> YearMonth.from(app.appliedAt()).equals(month))
                .count();
    }

    public record Count(int total, int thisMonth) {}
}
