package io.github.akolpako.jobscrawler.application.port.out.company;

import java.util.Optional;

/**
 * The logos of companies, one per company, apart from the companies themselves: a company is read and written whole
 * far more often than its logo is shown. Which company has one is the company's {@code logo}; the store only keeps
 * the picture.
 */
public interface CompanyLogoStore {

    /** Stores the logo of {@code companyId}, replacing one it had. */
    void save(String companyId, LogoPng logo);

    Optional<LogoPng> find(String companyId);

    /** Removes the logo of {@code companyId}; nothing happens when it has none. */
    void delete(String companyId);
}
