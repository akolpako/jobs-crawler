package io.github.akolpako.jobscrawler.adapter.in.mcp.company;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import io.github.akolpako.jobscrawler.domain.company.Company;
import org.jspecify.annotations.Nullable;

/**
 * @param reviews {@code null} when the search did not show the number of reviews
 * @param source  the rating site, for example kununu
 */
record EmployerRatingInput(
        @JsonPropertyDescription("The rating, for example 3.9")
        double value,

        @JsonPropertyDescription("Number of reviews; leave out when not shown") @Nullable
        Integer reviews,

        @JsonPropertyDescription("The rating site, for example kununu")
        String source) {

    Company.EmployerRating toDomain() {
        return new Company.EmployerRating(value, reviews, source);
    }
}
