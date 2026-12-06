package io.github.akolpako.jobscrawler.domain.cv;

/** How much a finding of a check matters, from nothing to fix to a CV an applicant tracking system cannot read. */
public enum CvSeverity {
    OK,
    INFO,
    WARN,
    FAIL;

    /** The graver of the two. */
    public CvSeverity or(CvSeverity other) {
        return compareTo(other) >= 0 ? this : other;
    }
}
