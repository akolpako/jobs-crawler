package io.github.akolpako.jobscrawler.adapter.in.mcp.review;

import io.github.akolpako.jobscrawler.application.port.in.review.Review.ReviewList;
import java.util.List;

record ReviewListView(String key, String name, String rule, int count, List<ReviewRowView> rows) {

    static ReviewListView from(ReviewList list) {
        return new ReviewListView(
                list.key(),
                list.name(),
                list.rule(),
                list.rows().size(),
                list.rows().stream().map(row -> ReviewRowView.from(row)).toList());
    }
}
