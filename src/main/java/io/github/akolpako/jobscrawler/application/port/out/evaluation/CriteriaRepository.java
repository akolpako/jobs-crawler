package io.github.akolpako.jobscrawler.application.port.out.evaluation;

import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import java.util.List;
import java.util.Optional;

/** Stores every version of the criteria. Versions are never changed; the newest is the active one. */
public interface CriteriaRepository {

    /**
     * Stores a new version.
     *
     * @throws DuplicateCriteriaVersionException when a version with its number is already stored
     */
    void insert(CriteriaVersion version);

    /** The newest version; empty until criteria are saved for the first time. */
    Optional<CriteriaVersion> findActive();

    Optional<CriteriaVersion> findByVersion(int version);

    /** Newest first. */
    List<CriteriaVersion> findAll();
}
