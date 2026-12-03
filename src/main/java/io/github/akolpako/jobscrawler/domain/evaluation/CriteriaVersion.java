package io.github.akolpako.jobscrawler.domain.evaluation;

import java.time.Instant;
import java.util.Objects;

/**
 * A saved version of the criteria. Every save makes a new version; the newest is the active one. A vacancy records
 * the version it was evaluated with.
 *
 * @param version starts at 1
 */
public record CriteriaVersion(int version, Instant createdAt, Criteria criteria) {

    public CriteriaVersion {
        if (version < 1) {
            throw new IllegalArgumentException("Criteria versions start at 1");
        }
        Objects.requireNonNull(createdAt, "createdAt");
        Objects.requireNonNull(criteria, "criteria");
    }

    public static CriteriaVersion first(Criteria criteria, Instant now) {
        return new CriteriaVersion(1, now, criteria);
    }

    /** The version that replaces this one when the user saves {@code criteria}. */
    public CriteriaVersion next(Criteria criteria, Instant now) {
        return new CriteriaVersion(version + 1, now, criteria);
    }
}
