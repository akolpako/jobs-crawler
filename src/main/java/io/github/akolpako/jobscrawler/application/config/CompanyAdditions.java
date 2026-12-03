package io.github.akolpako.jobscrawler.application.config;

import io.github.akolpako.jobscrawler.application.port.out.company.CompanyRepository;
import io.github.akolpako.jobscrawler.application.port.out.company.DuplicateCompanyException;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.company.CompanyNames;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * Adds the companies of a preset or a {@code config} archive that the database knows by none of their names; a known
 * company stays as it is. A company another instance added first is not added again and not counted.
 */
final class CompanyAdditions {

    private CompanyAdditions() {}

    /** @return how many companies were added */
    static int add(CompanyRepository companies, List<Company> candidates, CompanyNames names) {
        List<Company> known = new ArrayList<>(companies.findAll());
        int added = 0;
        for (Company company : candidates) {
            if (known.stream().noneMatch(stored -> sameCompany(stored, company, names))
                    && inserted(companies, company, known)) {
                added++;
            }
        }
        return added;
    }

    private static boolean inserted(CompanyRepository companies, Company company, List<Company> known) {
        try {
            known.add(companies.insert(company));
            return true;
        } catch (DuplicateCompanyException e) {
            return false;
        }
    }

    private static boolean sameCompany(Company stored, Company candidate, CompanyNames names) {
        return Stream.concat(Stream.of(candidate.name()), candidate.aliases().stream())
                .anyMatch(name -> stored.knownAs(name, names));
    }
}
