package io.github.akolpako.jobscrawler.domain.duplicate;

/** What the user said about two vacancies that may be one. */
public enum UserVerdict {
    /** One vacancy: merged into the other one. */
    MERGED,
    /** Two vacancies: the link between them goes. */
    NOT_DUPLICATE,
    /** A merged vacancy is not the same as its primary after all: split off, no link left. */
    SPLIT
}
