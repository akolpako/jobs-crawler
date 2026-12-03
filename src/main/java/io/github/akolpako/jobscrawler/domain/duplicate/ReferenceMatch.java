package io.github.akolpako.jobscrawler.domain.duplicate;

import java.util.Collections;
import java.util.Set;

/** How the reference numbers in two texts relate. A number in one text only says nothing. */
public enum ReferenceMatch {
    /** A number in common. */
    SAME,
    /** Both texts give numbers, none in common: two vacancies, whatever the text. */
    DIFFERS,
    /** One text or both give no number. */
    NONE;

    static ReferenceMatch between(Set<String> one, Set<String> other) {
        if (one.isEmpty() || other.isEmpty()) {
            return NONE;
        }
        return Collections.disjoint(one, other) ? DIFFERS : SAME;
    }
}
