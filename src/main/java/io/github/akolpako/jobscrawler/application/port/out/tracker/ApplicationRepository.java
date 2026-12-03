package io.github.akolpako.jobscrawler.application.port.out.tracker;

import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.tracker.Application;
import java.util.List;
import java.util.Optional;

/** Stores the user's applications. */
public interface ApplicationRepository {

    /**
     * Stores a new application and assigns its id.
     *
     * @return the stored application with its id and its first version
     * @throws IllegalArgumentException      when the application already has an id or a version
     * @throws DuplicateApplicationException when an application to its vacancy is already stored, or, for one
     *                                       outside the pipeline, one with a common
     *                                       {@linkplain Application#registrationKeys() registration key}
     */
    Application insert(Application application);

    /**
     * Writes a stored application over the copy it was read from.
     *
     * @return the application with its new version
     * @throws IllegalArgumentException      when the application has no id or no version
     * @throws ConcurrentUpdateException     when the stored copy changed since it was read, or is gone
     * @throws DuplicateApplicationException when another application holds one of its registration keys
     */
    Application update(Application application);

    Optional<Application> findById(String id);

    /** The application to the vacancy; empty when the user has not applied through the pipeline. */
    Optional<Application> findByVacancyId(String vacancyId);

    /** Newest first by {@link Application#appliedAt()}. */
    List<Application> findAll();

    /** Applications to the company, newest first. */
    List<Application> findByCompanyId(String companyId);

    /**
     * Links the applications of one company to another, when the user merges two records of one company.
     *
     * @return how many applications were moved
     */
    int moveToCompany(String fromCompanyId, String toCompanyId);
}
