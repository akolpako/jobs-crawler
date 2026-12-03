package io.github.akolpako.jobscrawler.adapter.in.mcp.review;

import io.github.akolpako.jobscrawler.adapter.in.mcp.duplicate.PostingView;
import io.github.akolpako.jobscrawler.application.port.in.review.Review.DuplicatePair;

/** @param original the earlier vacancy {@code vacancy} may repeat */
record DuplicatePairView(PostingView vacancy, PostingView original, double similarity) {

    static DuplicatePairView from(DuplicatePair pair) {
        return new DuplicatePairView(
                PostingView.from(pair.vacancy()),
                PostingView.from(pair.original()),
                pair.link().similarity());
    }
}
