package io.github.akolpako.jobscrawler.adapter.in.rest.review;

import io.github.akolpako.jobscrawler.application.port.in.company.ShownCompanies;
import io.github.akolpako.jobscrawler.application.port.in.review.Review;
import io.github.akolpako.jobscrawler.application.port.in.review.Review.Duplicates;
import io.github.akolpako.jobscrawler.application.port.in.review.Review.ReviewList;
import io.github.akolpako.jobscrawler.domain.place.CityPlaces;
import java.util.List;
import java.util.Map;

/**
 * @param key  the band key, {@code watch} for the watch list (rated vacancies of watched companies),
 *             {@code duplicates} for the possible duplicates or {@code rejected} for the vacancies rejected lately
 * @param rule the band's scores in words
 * @param rows best first
 */
record ReviewListBody(String key, String name, String rule, int count, List<ReviewRowBody> rows) {

    static ReviewListBody from(ReviewList list, Map<String, CityPlaces> places, ShownCompanies companies) {
        return new ReviewListBody(
                list.key(),
                list.name(),
                list.rule(),
                list.rows().size(),
                list.rows().stream()
                        .map(row -> ReviewRowBody.from(row, places, companies))
                        .toList());
    }

    static ReviewListBody from(Duplicates duplicates, Map<String, CityPlaces> places, ShownCompanies companies) {
        return new ReviewListBody(
                Review.DUPLICATES_LIST,
                duplicates.name(),
                duplicates.rule(),
                duplicates.pairs().size(),
                duplicates.pairs().stream()
                        .map(pair -> ReviewRowBody.from(pair, places, companies))
                        .toList());
    }
}
