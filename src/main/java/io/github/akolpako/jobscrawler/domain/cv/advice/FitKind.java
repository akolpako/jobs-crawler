package io.github.akolpako.jobscrawler.domain.cv.advice;

/** What a recommendation for a vacancy asks of the CV; none of them adds a fact the CV does not have. */
public enum FitKind {
    EMPHASIZE,
    REORDER,
    REPHRASE,
    /** Experience the CV does not show: the recommendation asks whether it is true, never claims it. */
    ADD_IF_TRUE,
    CUT
}
