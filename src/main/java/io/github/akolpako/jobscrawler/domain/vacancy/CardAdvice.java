package io.github.akolpako.jobscrawler.domain.vacancy;

/** What the check of a card advised for a vacancy it did not reject. */
public enum CardAdvice {
    /** Download the text in its turn. */
    DOWNLOAD,
    /** The card hints at a failing rule without showing it: the text waits behind the others. */
    LATER
}
