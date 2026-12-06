package io.github.akolpako.jobscrawler.domain.cv;

/** Where the CV gives a contact. */
public enum ContactPlace {
    BODY,
    /** Only in the repeated header or footer, which many parsers skip. */
    HEADER_ONLY,
    MISSING
}
