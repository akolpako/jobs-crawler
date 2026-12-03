package io.github.akolpako.jobscrawler.domain.fixture;

import io.github.akolpako.jobscrawler.domain.tracker.Application;
import io.github.akolpako.jobscrawler.domain.tracker.ApplicationEvent;
import io.github.akolpako.jobscrawler.domain.vacancy.FileRef;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.IntStream;
import org.jspecify.annotations.Nullable;

/**
 * An application not stored yet, to vacancy {@code vacancy-1}. Only one application per vacancy can be stored: a
 * second one in the same repository needs {@link #withVacancyId} or {@link #outsidePipeline}.
 */
public final class ApplicationFixture {

    private @Nullable String id;
    private String company = "Example Post AG";
    private @Nullable String companyId = "company-1";
    private String role = "Senior Java Engineer";
    private @Nullable String vacancyId = "vacancy-1";
    private @Nullable String link = "https://www.jobs.ch/en/vacancies/detail/example-1/";
    private LocalDate appliedAt = LocalDate.of(2026, 11, 10);
    private @Nullable String channel;
    private @Nullable String salary;
    private @Nullable String notePath;
    private List<FileRef> files = List.of();
    private List<ApplicationEvent> events = List.of();
    private @Nullable Long version;

    private ApplicationFixture() {}

    public static ApplicationFixture create() {
        return new ApplicationFixture();
    }

    /** As a repository returns it. */
    public ApplicationFixture withId(String id) {
        this.id = id;
        return this;
    }

    public ApplicationFixture withCompany(String company) {
        this.company = company;
        return this;
    }

    public ApplicationFixture withCompanyId(String companyId) {
        this.companyId = companyId;
        return this;
    }

    /** A company that is not in the registry. */
    public ApplicationFixture withoutCompanyId() {
        this.companyId = null;
        return this;
    }

    public ApplicationFixture withRole(String role) {
        this.role = role;
        return this;
    }

    public ApplicationFixture withVacancyId(String vacancyId) {
        this.vacancyId = vacancyId;
        return this;
    }

    public ApplicationFixture withoutVacancyId() {
        this.vacancyId = null;
        return this;
    }

    /** Applied outside the pipeline: no company, vacancy or link known. */
    public ApplicationFixture outsidePipeline() {
        this.companyId = null;
        this.vacancyId = null;
        this.link = null;
        return this;
    }

    public ApplicationFixture withLink(String link) {
        this.link = link;
        return this;
    }

    public ApplicationFixture withoutLink() {
        this.link = null;
        return this;
    }

    public ApplicationFixture withAppliedAt(LocalDate appliedAt) {
        this.appliedAt = appliedAt;
        return this;
    }

    public ApplicationFixture withNote(String notePath, FileRef... files) {
        this.notePath = notePath;
        this.files = List.of(files);
        return this;
    }

    public ApplicationFixture withChannel(String channel) {
        this.channel = channel;
        return this;
    }

    public ApplicationFixture withSalary(String salary) {
        this.salary = salary;
        return this;
    }

    /** The timeline after sending, ordered by day; none unless set. */
    public ApplicationFixture withEvents(ApplicationEvent... events) {
        this.events = List.of(events);
        return this;
    }

    /** As many notes, all dated {@code day}, as an application keeps: one more event is refused. */
    public ApplicationFixture withFullTimeline(LocalDate day) {
        this.events = IntStream.range(0, Application.MAX_EVENTS)
                .<ApplicationEvent>mapToObj(n -> new ApplicationEvent.Note(day, "Call " + n))
                .toList();
        return this;
    }

    /** As a repository returns it. */
    public ApplicationFixture withVersion(long version) {
        this.version = version;
        return this;
    }

    public Application build() {
        return new Application(
                id, company, companyId, role, vacancyId, link, appliedAt, channel, salary, notePath, files, events,
                version);
    }
}
