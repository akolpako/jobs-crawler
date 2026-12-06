package io.github.akolpako.jobscrawler.application.port.out.cv;

import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.cv.Cv;
import java.util.Optional;

/** Stores the one {@link Cv} record; the bytes of its file are in {@link CvFileStore}. */
public interface CvRepository {

    /** Empty while no CV is uploaded. */
    Optional<Cv> find();

    /**
     * Creates the record when its version is {@code null}, replaces it otherwise.
     *
     * @return the CV as stored, with its new version
     * @throws ConcurrentUpdateException when a CV is stored already (creating) or with another version
     */
    Cv save(Cv cv);

    /**
     * Deletes the record stored with this version.
     *
     * @return the deleted record, whose file is to be deleted next
     * @throws ConcurrentUpdateException when the record has another version or is gone
     */
    Cv delete(long version);
}
