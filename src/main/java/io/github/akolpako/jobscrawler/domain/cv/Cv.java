package io.github.akolpako.jobscrawler.domain.cv;

import io.github.akolpako.jobscrawler.domain.cv.advice.CvReview;
import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * The one CV of the user. A new file replaces it whole under a new {@code cvId}, the number of the upload, by which
 * results for a vacancy tell which file they belong to.
 *
 * @param size    bytes of the file
 * @param sha256  of the file, to tell the same file uploaded again
 * @param review  the general recommendations on this upload; {@code null} until a model or the agent wrote them
 * @param version {@code null} before the first save
 */
public record Cv(
        String cvId,
        String fileName,
        CvFormat format,
        int size,
        String sha256,
        Instant uploadedAt,
        CvExtract extract,
        @Nullable CvReview review,
        @Nullable Long version) {

    public Cv {
        Objects.requireNonNull(cvId, "cvId");
        Objects.requireNonNull(fileName, "fileName");
        Objects.requireNonNull(format, "format");
        Objects.requireNonNull(sha256, "sha256");
        Objects.requireNonNull(uploadedAt, "uploadedAt");
        Objects.requireNonNull(extract, "extract");
    }

    /**
     * The CV of a new upload, to be saved over the one the client read.
     *
     * @param version the version of the CV the client replaces; {@code null} for the first upload
     */
    public static Cv uploaded(String cvId, CvUpload upload, ReadFile read, Instant at, @Nullable Long version) {
        return new Cv(
                cvId,
                upload.fileName(),
                read.format(),
                upload.size(),
                upload.sha256(),
                at,
                read.extract(),
                null,
                version);
    }

    /** As stored with this version. */
    public Cv withVersion(long version) {
        return new Cv(cvId, fileName, format, size, sha256, uploadedAt, extract, review, version);
    }

    /** With these general recommendations in place of any earlier. */
    public Cv withReview(CvReview changed) {
        return new Cv(cvId, fileName, format, size, sha256, uploadedAt, extract, changed, version);
    }

    /** Whether a model can read the CV: without text there is nothing to recommend on. */
    public boolean hasText() {
        return CvChecks.hasText(extract);
    }

    public boolean isSameFile(CvUpload upload) {
        return sha256.equals(upload.sha256());
    }
}
