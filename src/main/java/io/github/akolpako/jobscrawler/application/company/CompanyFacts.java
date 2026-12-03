package io.github.akolpako.jobscrawler.application.company;

import io.github.akolpako.jobscrawler.application.port.out.company.CompanyRepository;
import io.github.akolpako.jobscrawler.application.port.out.tracker.ApplicationRepository;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.evaluation.SystemFlag;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/** What the evaluation reads about the companies of vacancies: the companies themselves and their system flags. */
public final class CompanyFacts {

    private final CompanyRepository companies;
    private final ApplicationRepository applications;
    private final PipelineClock clock;

    public CompanyFacts(CompanyRepository companies, ApplicationRepository applications, PipelineClock clock) {
        this.companies = companies;
        this.applications = applications;
        this.clock = clock;
    }

    /** A lookup for one pass over a queue, reading each company once. */
    public CompanyLookup lookup() {
        return new CompanyLookup(companies);
    }

    /** @return {@code null} when the vacancy has no company or its company is gone */
    public @Nullable Company of(Vacancy vacancy) {
        String companyId = vacancy.companyId();
        return companyId == null ? null : companies.findById(companyId).orElse(null);
    }

    /** The stored companies of {@code vacancies}, each once. */
    public List<Company> of(List<Vacancy> vacancies) {
        return vacancies.stream()
                .map(Vacancy::companyId)
                .filter(Objects::nonNull)
                .distinct()
                .map(companies::findById)
                .flatMap(Optional::stream)
                .toList();
    }

    /** The flags the company gives its vacancies today; none for {@code null}, a posting that hides the employer. */
    public Set<SystemFlag> flags(@Nullable Company company) {
        return CompanyFlags.of(company, applications, clock.today());
    }
}
