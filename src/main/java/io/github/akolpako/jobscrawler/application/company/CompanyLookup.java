package io.github.akolpako.jobscrawler.application.company;

import io.github.akolpako.jobscrawler.application.port.out.company.CompanyRepository;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * The companies of one pass over a queue, each read once: many waiting vacancies share a company. Lives for one
 * call only.
 */
public final class CompanyLookup {

    private final CompanyRepository companies;
    private final Map<String, Optional<Company>> read = new HashMap<>();

    CompanyLookup(CompanyRepository companies) {
        this.companies = companies;
    }

    /** @return {@code null} when the vacancy has no company or its company is gone */
    public @Nullable Company of(Vacancy vacancy) {
        String companyId = vacancy.companyId();
        return companyId == null
                ? null
                : read.computeIfAbsent(companyId, companies::findById).orElse(null);
    }
}
