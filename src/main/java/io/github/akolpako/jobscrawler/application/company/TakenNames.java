package io.github.akolpako.jobscrawler.application.company;

import io.github.akolpako.jobscrawler.application.port.out.company.CompanyRepository;
import io.github.akolpako.jobscrawler.application.port.out.company.DuplicateCompanyException;
import io.github.akolpako.jobscrawler.application.port.out.config.SettingsRepository;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.company.CompanyEdit;
import io.github.akolpako.jobscrawler.domain.company.CompanyNames;
import io.github.akolpako.jobscrawler.domain.config.Settings;
import java.util.List;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * Refuses a name or alias by which another company is already known. Names are compared after dropping the legal
 * suffixes of the current settings, so {@code Bigtech} is taken by {@code Bigtech Inc}; the unique name key of the
 * store keeps the suffixes and does not catch that.
 */
public final class TakenNames {

    private final CompanyRepository companies;
    private final SettingsRepository settings;

    public TakenNames(CompanyRepository companies, SettingsRepository settings) {
        this.companies = companies;
        this.settings = settings;
    }

    /**
     * @param ownId the company that gets the names; {@code null} for a new one
     * @throws DuplicateCompanyException naming the first taken name
     */
    void requireFree(@Nullable String ownId, CompanyEdit edit) {
        CompanyNames names = settings.find()
                .map(Settings::companyNames)
                .orElseGet(() -> new CompanyNames(Settings.DEFAULT_COMPANY_SUFFIXES));
        List<Company> others = companies.findAll().stream()
                .filter(company -> ownId == null || !ownId.equals(company.id()))
                .toList();
        Stream.concat(Stream.of(edit.name()), edit.aliases().stream())
                .filter(name -> others.stream().anyMatch(other -> other.knownAs(name, names)))
                .findFirst()
                .ifPresent(name -> {
                    throw new DuplicateCompanyException(name);
                });
    }
}
