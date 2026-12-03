package io.github.akolpako.jobscrawler.domain.vacancy;

import io.github.akolpako.jobscrawler.domain.shared.Texts;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * Where a vacancy was found. A vacancy has one per site that lists it.
 *
 * @param source     source id, for example {@code jobsch}
 * @param externalId the vacancy's id on that source
 * @param postedAt   first publication date; {@code null} when the source does not give one
 * @param goneAt     when the site said it took the vacancy down; {@code null} while the site has it
 * @param logoUrl    the employer's logo as the site shows it with the posting; {@code null} when the site gave none,
 *                   and for postings stored before the site's logo was read
 */
public record SourceRef(
        String source,
        String externalId,
        String url,
        @Nullable LocalDate postedAt,
        Instant lastSeenAt,
        @Nullable Instant goneAt,
        @Nullable String logoUrl) {

    public SourceRef {
        Texts.requireNonBlank(source, "source");
        Texts.requireNonBlank(externalId, "externalId");
        Texts.requireNonBlank(url, "url");
        Objects.requireNonNull(lastSeenAt, "lastSeenAt");
        logoUrl = logoUrl == null || logoUrl.isBlank() ? null : logoUrl.strip();
    }

    /** A reference the site still has, without a logo. */
    public SourceRef(String source, String externalId, String url, @Nullable LocalDate postedAt, Instant lastSeenAt) {
        this(source, externalId, url, postedAt, lastSeenAt, null, null);
    }

    /** Whether the site took the vacancy down. */
    public boolean gone() {
        return goneAt != null;
    }

    /** This reference taken down by the site at {@code at}. */
    public SourceRef takenDown(Instant at) {
        return new SourceRef(source, externalId, url, postedAt, lastSeenAt, Objects.requireNonNull(at, "at"), logoUrl);
    }

    /** This reference with the logo the site showed; a logo it has already stays. */
    public SourceRef withLogo(String link) {
        if (logoUrl != null) {
            return this;
        }
        return new SourceRef(
                source, externalId, url, postedAt, lastSeenAt, goneAt, Texts.requireNonBlank(link, "link"));
    }
}
