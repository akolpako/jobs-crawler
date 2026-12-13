package io.github.akolpako.jobscrawler.domain.duplicate;

/** What the server does with a vacancy whose text just came and an earlier one. */
public enum PairVerdict {
    /** The same vacancy on another site: merged into the earlier one. */
    MERGED,
    /** A repost of a vacancy the user rejected: merged and out of sight. */
    MERGED_HIDDEN,
    /** Two vacancies listed at once on one site, the employer hires twice or in two places: linked. */
    PARALLEL,
    /** The earlier one taken down or no longer listed: posted again, linked, through the pipeline anew. */
    REPOSTED,
    /** Maybe one vacancy, maybe two: linked for the user to decide. */
    DOUBTFUL,
    /** Two vacancies, nothing to show. */
    NONE;

    /** Whether the later vacancy becomes part of the earlier one. */
    public boolean merges() {
        return switch (this) {
            case MERGED, MERGED_HIDDEN -> true;
            case PARALLEL, REPOSTED, DOUBTFUL, NONE -> false;
        };
    }
}
