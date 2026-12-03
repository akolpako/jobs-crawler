package io.github.akolpako.jobscrawler.adapter.in.mcp.review;

import io.github.akolpako.jobscrawler.application.port.in.review.Review.Duplicates;
import java.util.List;

/** @param threshold the similarity from which postings on two sites merge on their own */
record DuplicatesView(double threshold, List<DuplicatePairView> pairs) {

    static DuplicatesView from(Duplicates duplicates) {
        return new DuplicatesView(
                duplicates.threshold(),
                duplicates.pairs().stream().map(DuplicatePairView::from).toList());
    }
}
