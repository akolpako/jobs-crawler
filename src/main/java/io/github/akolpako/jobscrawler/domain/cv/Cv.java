package io.github.akolpako.jobscrawler.domain.cv;

import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * The one CV of the user. A new file replaces it whole under a new {@code cvId}, the number of the upload, by which
 * results for a vacancy tell which file they belong to.
 *
 * @param size    bytes of the file
 * @param sha256  of the file, to tell the same file uploaded again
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
                cvId, upload.fileName(), read.format(), upload.size(), upload.sha256(), at, read.extract(), version);
    }

    /** As stored with this version. */
    public Cv withVersion(long version) {
        return new Cv(cvId, fileName, format, size, sha256, uploadedAt, extract, version);
    }

    public boolean isSameFile(CvUpload upload) {
        return sha256.equals(upload.sha256());
    }
}
