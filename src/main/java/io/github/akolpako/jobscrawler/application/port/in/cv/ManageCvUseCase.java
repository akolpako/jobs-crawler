package io.github.akolpako.jobscrawler.application.port.in.cv;

import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.cv.Cv;
import io.github.akolpako.jobscrawler.domain.cv.CvUpload;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/** Uploads, replaces, deletes and reads the one CV of the user. */
public interface ManageCvUseCase {

    /** Empty while no CV is uploaded. */
    Optional<Cv> cv();

    /**
     * Reads the file and stores it as the CV; the same file as the stored one changes nothing.
     *
     * @param version the version of the CV the client replaces; {@code null} for the first upload
     * @return the CV as stored
     * @throws InvalidValueException     when the file is not a CV the server reads
     * @throws ConcurrentUpdateException when the CV changed since the client read it
     */
    Cv upload(CvUpload upload, @Nullable Long version);

    /**
     * @throws CvMissingException        when no CV is uploaded
     * @throws ConcurrentUpdateException when the CV has another version
     */
    void delete(long version);

    /** @throws CvMissingException when no CV is uploaded */
    Cv require();

    /** @throws CvMissingException when no CV is uploaded or its file is gone */
    CvFile file();
}
