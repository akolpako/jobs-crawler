package io.github.akolpako.jobscrawler.domain.duplicate;

/**
 * The verdict of an entry of the journal of duplicates, whoever decided: the server's {@link PairVerdict} or the
 * user's {@link UserVerdict}. A merge is one verdict for both, so a list of merged pairs holds either.
 */
public enum JournalVerdict {
    MERGED,
    MERGED_HIDDEN,
    PARALLEL,
    REPOSTED,
    DOUBTFUL,
    NONE,
    NOT_DUPLICATE,
    SPLIT;

    public static JournalVerdict of(PairVerdict verdict) {
        return switch (verdict) {
            case MERGED -> MERGED;
            case MERGED_HIDDEN -> MERGED_HIDDEN;
            case PARALLEL -> PARALLEL;
            case REPOSTED -> REPOSTED;
            case DOUBTFUL -> DOUBTFUL;
            case NONE -> NONE;
        };
    }

    public static JournalVerdict of(UserVerdict verdict) {
        return switch (verdict) {
            case MERGED -> MERGED;
            case NOT_DUPLICATE -> NOT_DUPLICATE;
            case SPLIT -> SPLIT;
        };
    }
}
