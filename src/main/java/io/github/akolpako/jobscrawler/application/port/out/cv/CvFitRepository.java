package io.github.akolpako.jobscrawler.application.port.out.cv;

import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvFitAdvice;
import java.time.Instant;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/** The recommendations on the CV for vacancies, one record per vacancy. */
public interface CvFitRepository {

    Optional<CvFitAdvice> find(String vacancyId);

    /**
     * Creates the record when its version is {@code null}, replaces it otherwise.
     *
     * @return the record as stored, with its new version
     * @throws ConcurrentUpdateException when one is stored already (creating) or with another version
     */
    CvFitAdvice save(CvFitAdvice advice);

    /** Deletes the records of one upload of the CV. */
    void deleteOfCv(String cvId);

    void deleteAll();

    /**
     * Deletes the records written before {@code before} for another upload than {@code keep}.
     *
     * @param keep the {@code cvId} of the CV; {@code null} when there is no CV
     * @return how many were deleted
     */
    long deleteOrphans(@Nullable String keep, Instant before);
}
