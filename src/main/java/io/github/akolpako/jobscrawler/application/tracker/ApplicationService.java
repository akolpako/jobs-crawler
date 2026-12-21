package io.github.akolpako.jobscrawler.application.tracker;

import io.github.akolpako.jobscrawler.application.port.in.shared.SettingsNotConfiguredException;
import io.github.akolpako.jobscrawler.application.port.in.tracker.ApplicationPage;
import io.github.akolpako.jobscrawler.application.port.in.tracker.ApplicationQuery;
import io.github.akolpako.jobscrawler.application.port.in.tracker.ApplicationRegistration;
import io.github.akolpako.jobscrawler.application.port.in.tracker.ApplicationUpdate;
import io.github.akolpako.jobscrawler.application.port.in.tracker.Registration;
import io.github.akolpako.jobscrawler.application.port.in.tracker.TimelineEntry;
import io.github.akolpako.jobscrawler.application.port.in.tracker.TrackApplicationsUseCase;
import io.github.akolpako.jobscrawler.application.port.in.tracker.UnknownApplicationException;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.application.port.out.company.CompanyRepository;
import io.github.akolpako.jobscrawler.application.port.out.config.SettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.application.port.out.tracker.ApplicationRepository;
import io.github.akolpako.jobscrawler.application.port.out.tracker.DuplicateApplicationException;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.application.shared.OptimisticRetry;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.company.CompanyNames;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.tracker.Application;
import io.github.akolpako.jobscrawler.domain.tracker.TrackerRefusal;
import io.github.akolpako.jobscrawler.domain.vacancy.FileRef;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatusName;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Applications sent outside the pipeline are registered once and linked to a stored company by its name or aliases.
 * A registration that lost to another one with the same keys returns the one that won. A change of the paths of an
 * application of the pipeline moves the preparation of its vacancy too, in a write of its own after the application.
 */
public class ApplicationService implements TrackApplicationsUseCase {

    private final ApplicationRepository applications;
    private final CompanyRepository companies;
    private final SettingsRepository settings;
    private final VacancyRepository vacancies;
    private final PipelineClock clock;

    public ApplicationService(
            ApplicationRepository applications,
            CompanyRepository companies,
            SettingsRepository settings,
            VacancyRepository vacancies,
            PipelineClock clock) {
        this.applications = applications;
        this.companies = companies;
        this.settings = settings;
        this.vacancies = vacancies;
        this.clock = clock;
    }

    @Override
    public List<Application> list() {
        return applications.findAll();
    }

    @Override
    public ApplicationPage page(ApplicationQuery query) {
        List<Company> known = query.search() == null ? List.of() : companies.findAll();
        return ApplicationPages.of(applications.findAll(), known, query, clock.today());
    }

    @Override
    public Registration register(ApplicationRegistration registration) {
        LocalDate today = clock.today();
        LocalDate given = registration.appliedAt();
        LocalDate appliedAt = given == null ? today : given;
        Application.requireSentBy(appliedAt, today);
        Optional<Application> same = findSame(registration, appliedAt);
        if (same.isPresent()) {
            return new Registration(same.get(), true);
        }
        Application fresh = newApplication(registration, appliedAt);
        try {
            return new Registration(applications.insert(fresh), false);
        } catch (DuplicateApplicationException e) {
            return findSame(registration, appliedAt)
                    .map(found -> new Registration(found, true))
                    .orElseThrow(() -> e);
        }
    }

    @Override
    public Application update(String id, ApplicationUpdate update, @Nullable Long expectedVersion) {
        Application updated = expectedVersion == null
                ? OptimisticRetry.call(() -> write(id, update, null))
                : write(id, update, expectedVersion);
        String vacancyId = updated.vacancyId();
        if (vacancyId != null && update.movesPaths()) {
            OptimisticRetry.run(() -> relocate(vacancyId, update.notePath(), update.files()));
        }
        return updated;
    }

    private Optional<Application> findSame(ApplicationRegistration registration, LocalDate appliedAt) {
        return applications.findAll().stream()
                .filter(stored ->
                        stored.isSameAs(registration.company(), registration.role(), registration.link(), appliedAt))
                .findFirst();
    }

    private Application newApplication(ApplicationRegistration registration, LocalDate appliedAt) {
        CompanyNames names =
                settings.find().orElseThrow(SettingsNotConfiguredException::new).companyNames();
        String companyId = companies.findAll().stream()
                .filter(company -> company.knownAs(registration.company(), names))
                .map(company -> Objects.requireNonNull(company.id(), "stored company has no id"))
                .findFirst()
                .orElse(null);
        return new Application(
                        null,
                        registration.company(),
                        companyId,
                        registration.role(),
                        null,
                        registration.link(),
                        appliedAt,
                        null,
                        null,
                        null,
                        List.of(),
                        List.of(),
                        null)
                .withChannel(registration.channel())
                .withSalary(registration.salary())
                .withPaths(registration.notePath(), registration.files());
    }

    private Application write(String id, ApplicationUpdate update, @Nullable Long expectedVersion) {
        Application stored = applications.findById(id).orElseThrow(() -> new UnknownApplicationException(id));
        if (expectedVersion != null && !expectedVersion.equals(stored.version())) {
            throw new ConcurrentUpdateException(StoreRefusal.APPLICATION_CHANGED.with());
        }
        return applications.update(changed(stored, update));
    }

    private Application changed(Application stored, ApplicationUpdate update) {
        LocalDate today = clock.today();
        Application next = stored;
        LocalDate appliedAt = update.appliedAt();
        if (appliedAt != null) {
            next = next.withAppliedAt(appliedAt, today);
        }
        TimelineEntry event = update.event();
        if (event != null) {
            LocalDate at = event.at();
            next = next.withEvent(at == null ? today : at, event.status(), event.note(), today);
        }
        String channel = update.channel();
        if (channel != null) {
            next = next.withChannel(channel);
        }
        String salary = update.salary();
        if (salary != null) {
            next = next.withSalary(salary);
        }
        return next.withPaths(update.notePath(), update.files());
    }

    private void relocate(String vacancyId, @Nullable String notePath, List<FileRef> files) {
        Vacancy vacancy = vacancies.findById(vacancyId).orElseThrow(() -> new UnknownVacancyException(vacancyId));
        VacancyStatus status = vacancy.status();
        if (status != VacancyStatus.APPLIED) {
            throw new IllegalTransitionException(
                    TrackerRefusal.PREPARATION_NOT_MOVED.with(VacancyStatusName.of(status)));
        }
        if (vacancy.preparation().isEmpty()) {
            return;
        }
        vacancy.relocatePreparation(notePath, files);
        vacancies.update(vacancy);
    }
}
