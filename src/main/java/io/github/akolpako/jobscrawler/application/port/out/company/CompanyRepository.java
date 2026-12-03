package io.github.akolpako.jobscrawler.application.port.out.company;

import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.company.Company;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Stores companies. Only the {@link Company#nameKey() name key} is unique in the store: matching names after
 * dropping suffixes and against aliases is the application's job. Every write raises the version; a write of an
 * older version is refused.
 */
public interface CompanyRepository {

    /**
     * Stores a new company and assigns its id.
     *
     * @return the stored company with its id and first version
     * @throws IllegalArgumentException   when the company already has an id
     * @throws DuplicateCompanyException  when a company with its name key is already stored
     */
    Company insert(Company company);

    /**
     * Replaces a stored company.
     *
     * @return the company as stored, with its new version
     * @throws IllegalArgumentException   when the company has no id or no version
     * @throws ConcurrentUpdateException  when the stored company has another version or is gone
     * @throws DuplicateCompanyException  when another company has its new name key
     */
    Company update(Company company);

    Optional<Company> findById(String id);

    /** The stored companies of {@code ids}, in no particular order; unknown ids are left out. */
    List<Company> findByIds(Collection<String> ids);

    /** Ordered by name, ignoring case. */
    List<Company> findAll();

    /**
     * Removes the company as it was read; nothing happens when it is gone already.
     *
     * @throws IllegalArgumentException  when the company has no id or no version
     * @throws ConcurrentUpdateException when the stored company has another version
     */
    void delete(Company company);
}
