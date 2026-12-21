package io.github.akolpako.jobscrawler.application.port.in.company;

import io.github.akolpako.jobscrawler.domain.company.Company;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Reads companies with their briefs. */
public interface QueryCompaniesUseCase {

    Optional<Company> find(String id);

    /** Every company, by name ignoring case. */
    List<Company> list();

    /** The names of the stored companies among {@code ids}, by id; an id of no stored company is left out. */
    Map<String, String> namesOf(Collection<String> ids);
}
