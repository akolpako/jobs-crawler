package io.github.akolpako.jobscrawler.adapter.in.rest.cv;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.domain.cv.Cv;
import io.github.akolpako.jobscrawler.domain.cv.CvFormat;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * The stored CV without its text and file.
 *
 * @param size     bytes of the file
 * @param pages    {@code null} for a .docx, which has no pages
 * @param language {@code null} when the server cannot tell it
 * @param version  a replacement and a deletion send it back
 */
record CvBody(
        String cvId,
        String fileName,
        @KeysOf(CvFormat.class) String format,
        int size,
        @Nullable Integer pages,
        int words,
        @Nullable String language,
        Instant uploadedAt,
        long version) {

    static CvBody from(Cv cv) {
        Long version = cv.version();
        if (version == null) {
            throw new IllegalArgumentException("A CV without a version is not stored");
        }
        return new CvBody(
                cv.cvId(),
                cv.fileName(),
                ApiKeys.of(cv.format()),
                cv.size(),
                cv.extract().pages(),
                cv.extract().words(),
                cv.extract().language(),
                cv.uploadedAt(),
                version);
    }
}
