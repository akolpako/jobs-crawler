package io.github.akolpako.jobscrawler.adapter.out.model;

import io.github.akolpako.jobscrawler.domain.model.Effort;
import org.jspecify.annotations.Nullable;

/**
 * How long an answer may get at a level of effort. What a model thinks counts as its answer, so a level above the
 * usual ones needs more room than the limits measured at them.
 */
final class AnswerLimit {

    private static final int XHIGH_FACTOR = 2;
    private static final int MAX_FACTOR = 4;

    private AnswerLimit() {}

    /** The factors are assumed, not measured: an answer cut too early is asked again with a higher limit. */
    static int tokens(int usual, @Nullable Effort effort) {
        if (effort == Effort.MAX) {
            return usual * MAX_FACTOR;
        }
        return effort == Effort.XHIGH ? usual * XHIGH_FACTOR : usual;
    }
}
