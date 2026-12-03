package io.github.akolpako.jobscrawler.domain.duplicate;

import java.util.Set;

/** How the words of two titles relate. Order does not count; a site that drops a qualifier gives a subset. */
public enum TitleMatch {
    /** The same words. */
    SAME,
    /** The words of one are among those of the other. */
    COMPATIBLE,
    /** Neither holds the other, or a title has no words. */
    DIFFERENT;

    static TitleMatch between(Set<String> one, Set<String> other) {
        if (one.isEmpty() || other.isEmpty()) {
            return DIFFERENT;
        }
        if (one.equals(other)) {
            return SAME;
        }
        return one.containsAll(other) || other.containsAll(one) ? COMPATIBLE : DIFFERENT;
    }
}
