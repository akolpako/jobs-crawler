package io.github.akolpako.jobscrawler.domain.duplicate;

import java.util.Objects;

/**
 * Where an earlier vacancy stands next to one whose text just came; for a merged one, its group: the status of the
 * primary, a posting of the group on the same site, one of them seen by the search.
 *
 * @param sameSite the earlier one has a posting on the site of the new one
 * @param seen     a posting of it on that site was seen by the search of this run and is not taken down
 * @param status   what the status of the earlier one, or of its primary, means to the rules
 */
public record CandidateStanding(boolean sameSite, boolean seen, Status status) {

    public CandidateStanding {
        Objects.requireNonNull(status, "status");
    }

    /** On another site than the new one; whether it is seen there does not count. */
    public static CandidateStanding otherSite(Status status) {
        return new CandidateStanding(false, false, status);
    }

    public static CandidateStanding sameSite(boolean seen, Status status) {
        return new CandidateStanding(true, seen, status);
    }

    /** Still posted and listed by this run's search on the same site. */
    public boolean listed() {
        return seen && !closed();
    }

    boolean closed() {
        return status == Status.CLOSED;
    }

    boolean rejected() {
        return status == Status.REJECTED;
    }

    /** The statuses of an earlier vacancy that the rules tell apart. */
    public enum Status {
        /** Any status but the two below. */
        OPEN,
        /** Taken down by its sites. */
        CLOSED,
        /** Rejected by the user: a repost of it stays out of sight. */
        REJECTED
    }
}
