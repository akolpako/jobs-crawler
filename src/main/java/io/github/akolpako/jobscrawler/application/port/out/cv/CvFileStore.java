package io.github.akolpako.jobscrawler.application.port.out.cv;

import java.time.Instant;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * The bytes of uploaded files, one document per {@code cvId}. A file is only inserted and deleted, never changed, so it
 * carries no version; the time it was written tells an orphan of a failed upload from one still being saved.
 */
public interface CvFileStore {

    void insert(String cvId, byte[] bytes, Instant at);

    Optional<byte[]> find(String cvId);

    void delete(String cvId);

    /**
     * Deletes the files written before {@code before}, except the one of {@code keep}.
     *
     * @param keep the {@code cvId} the CV record points to; {@code null} when there is no CV
     * @return how many were deleted
     */
    long deleteOrphans(@Nullable String keep, Instant before);
}
