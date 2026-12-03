package io.github.akolpako.jobscrawler.adapter.in.mcp.company;

import io.github.akolpako.jobscrawler.domain.company.Company;
import org.jspecify.annotations.Nullable;

record EmployerRatingView(double value, @Nullable Integer reviews, String source) {

    static @Nullable EmployerRatingView from(Company.@Nullable EmployerRating rating) {
        return rating == null ? null : new EmployerRatingView(rating.value(), rating.reviews(), rating.source());
    }
}
