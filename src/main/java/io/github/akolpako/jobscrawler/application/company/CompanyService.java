package io.github.akolpako.jobscrawler.application.company;

import io.github.akolpako.jobscrawler.application.port.in.company.BriefUpdate;
import io.github.akolpako.jobscrawler.application.port.in.company.ManageCompaniesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.company.QueryCompaniesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.company.UnknownCompanyException;
import io.github.akolpako.jobscrawler.application.port.out.company.CompanyLogoStore;
import io.github.akolpako.jobscrawler.application.port.out.company.CompanyRepository;
import io.github.akolpako.jobscrawler.application.port.out.tracker.ApplicationRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.application.shared.OptimisticRetry;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import io.github.akolpako.jobscrawler.application.vacancy.VacancyChanges;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.company.CompanyEdit;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * A change of a company is written with the version the caller read; the vacancies it affects are then changed one
 * at a time, each read again and skipped when the change no longer applies to it.
 */
public class CompanyService implements ManageCompaniesUseCase, QueryCompaniesUseCase {

    private final CompanyRepository companies;
    private final VacancyRepository vacancies;
    private final ApplicationRepository applications;
    private final CompanyLogoStore logos;
    private final TakenNames taken;
    private final PipelineClock clock;

    public CompanyService(CompanyStores stores, TakenNames taken, PipelineClock clock) {
        this.companies = stores.companies();
        this.vacancies = stores.vacancies();
        this.applications = stores.applications();
        this.logos = stores.logos();
        this.taken = taken;
        this.clock = clock;
    }

    @Override
    public Company update(Company company) {
        String id = company.id();
        if (id == null) {
            throw new IllegalArgumentException("Company is not stored yet");
        }
        Company before = companies.findById(id).orElseThrow(() -> new UnknownCompanyException(id));
        Company stored = companies.update(company);
        carryOver(id, before, stored);
        return stored;
    }

    @Override
    public Company create(CompanyEdit edit) {
        taken.requireFree(null, edit);
        return companies.insert(Company.named(edit.name()).withUserFields(edit, null));
    }

    @Override
    public Company edit(String companyId, CompanyEdit edit, long version) {
        Company stored = companies.findById(companyId).orElseThrow(() -> new UnknownCompanyException(companyId));
        taken.requireFree(stored, edit);
        return update(stored.withUserFields(edit, version));
    }

    /**
     * Writes the kept company first and removes the merged one last, with the version it was merged with. When the
     * merged company changed meanwhile, the whole merge is done again from both stored companies; every step finds
     * done what an earlier attempt did, so a merge that stopped midway is finished by calling it again. The merged
     * company's logo goes with it.
     */
    @Override
    public Company merge(String keepId, String mergedId) {
        if (keepId.equals(mergedId)) {
            throw new InvalidValueException(CompanyServiceRefusal.SELF_MERGE.with());
        }
        return OptimisticRetry.call(() -> {
            Company merged = companies.findById(mergedId).orElseThrow(() -> new UnknownCompanyException(mergedId));
            Company keep = companies.findById(keepId).orElseThrow(() -> new UnknownCompanyException(keepId));
            Company kept = companies.update(keep.mergedWith(merged));
            for (VacancyStatus status : VacancyStatus.values()) {
                for (Vacancy found : vacancies.findByStatus(status)) {
                    if (mergedId.equals(found.companyId())) {
                        VacancyChanges.change(
                                vacancies,
                                found,
                                vacancy -> mergedId.equals(vacancy.companyId()),
                                vacancy -> vacancy.moveToCompany(keepId));
                    }
                }
            }
            carryOver(keepId, keep, kept);
            carryOver(keepId, merged, kept);
            applications.moveToCompany(mergedId, keepId);
            companies.delete(merged);
            logos.delete(mergedId);
            return kept;
        });
    }

    /**
     * Carries a change of the block over to the company's vacancies: blocking filters out those waiting for the text
     * or the evaluation; unblocking returns them. A watch changes no vacancy: the review reads it from the company.
     */
    private void carryOver(String id, Company before, Company after) {
        Instant now = clock.now();
        if (before.blocked() == null && after.blocked() != null) {
            change(
                    id,
                    vacancy -> true,
                    vacancy -> vacancy.filterOutBlocked(now),
                    VacancyStatus.DISCOVERED,
                    VacancyStatus.FETCHED,
                    VacancyStatus.PASSED);
        }
        if (before.blocked() != null && after.blocked() == null) {
            change(id, Vacancy::companyBlocked, vacancy -> vacancy.unblock(now), VacancyStatus.FILTERED);
        }
    }

    @Override
    public Company saveBrief(String companyId, BriefUpdate update) {
        Company.Brief written =
                new Company.Brief(update.text(), clock.today(), update.sources(), update.searchSuggestions());
        return OptimisticRetry.call(() -> {
            Company company = companies.findById(companyId).orElseThrow(() -> new UnknownCompanyException(companyId));
            Company.Briefs briefs = switch (update.kind()) {
                case SHORT -> new Company.Briefs(written, company.brief().fullBrief());
                case FULL -> new Company.Briefs(company.brief().shortBrief(), written);
            };
            List<Company.RedFlag> redFlags = update.redFlags();
            Company.EmployerRating rating = update.rating();
            Company.InterviewStyle style = update.interviewStyle();
            return companies.update(company.withFindings(
                    briefs,
                    redFlags == null ? company.redFlags() : redFlags,
                    rating == null ? company.rating() : rating,
                    style == null ? company.interviewStyle() : style));
        });
    }

    @Override
    public Company setReapplyAfter(String companyId, @Nullable LocalDate date) {
        return OptimisticRetry.call(() -> {
            Company company = companies.findById(companyId).orElseThrow(() -> new UnknownCompanyException(companyId));
            return companies.update(company.withReapplyAfter(date));
        });
    }

    @Override
    public Optional<Company> find(String id) {
        return companies.findById(id);
    }

    @Override
    public List<Company> list() {
        return companies.findAll();
    }

    @Override
    public Map<String, String> namesOf(Collection<String> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return companies.findByIds(ids).stream()
                .collect(Collectors.toMap(
                        company -> Objects.requireNonNull(company.id(), "stored company has no id"), Company::name));
    }

    private void change(
            String companyId, Predicate<Vacancy> which, Consumer<Vacancy> action, VacancyStatus... statuses) {
        List<VacancyStatus> from = List.of(statuses);
        Predicate<Vacancy> applies = vacancy ->
                from.contains(vacancy.status()) && companyId.equals(vacancy.companyId()) && which.test(vacancy);
        for (VacancyStatus status : from) {
            for (Vacancy found : vacancies.findByStatus(status)) {
                if (applies.test(found)) {
                    VacancyChanges.change(vacancies, found, applies, action);
                }
            }
        }
    }
}
