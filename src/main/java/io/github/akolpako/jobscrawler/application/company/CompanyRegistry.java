package io.github.akolpako.jobscrawler.application.company;

import io.github.akolpako.jobscrawler.application.port.out.company.CompanyRepository;
import io.github.akolpako.jobscrawler.application.port.out.company.DuplicateCompanyException;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.company.CompanyNames;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Finds the stored company for the names on cards and creates the missing ones. Names are compared after
 * normalisation and against aliases. Two callers meeting one new company at once, in this process or another
 * instance, both try to create it; the unique name key lets one of them through, and the other reads the companies
 * again and takes the one just created.
 */
public final class CompanyRegistry {

    private final CompanyRepository companies;

    public CompanyRegistry(CompanyRepository companies) {
        this.companies = companies;
    }

    /**
     * @return the stored company for each of {@code names}, new ones created
     */
    public Map<String, Company> resolve(Collection<String> names, CompanyNames compare) {
        if (names.isEmpty()) {
            return Map.of();
        }
        List<Company> known = new ArrayList<>(companies.findAll());
        Map<String, Company> resolved = new LinkedHashMap<>();
        for (String name : names) {
            Company company = find(known, name, compare).orElseGet(() -> create(known, name, compare));
            resolved.put(name, company);
        }
        return resolved;
    }

    private Company create(List<Company> known, String name, CompanyNames compare) {
        try {
            Company created = companies.insert(Company.named(name));
            known.add(created);
            return created;
        } catch (DuplicateCompanyException e) {
            known.clear();
            known.addAll(companies.findAll());
            return find(known, name, compare)
                    .or(() -> known.stream()
                            .filter(stored -> stored.nameKey().equals(CompanyNames.key(name)))
                            .findFirst())
                    .orElseThrow(() -> e);
        }
    }

    private static Optional<Company> find(List<Company> known, String name, CompanyNames compare) {
        return known.stream().filter(stored -> stored.knownAs(name, compare)).findFirst();
    }
}
