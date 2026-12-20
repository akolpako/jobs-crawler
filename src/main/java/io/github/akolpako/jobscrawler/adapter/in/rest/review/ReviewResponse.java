package io.github.akolpako.jobscrawler.adapter.in.rest.review;

import io.github.akolpako.jobscrawler.adapter.in.rest.run.RunResponse;
import io.github.akolpako.jobscrawler.application.port.in.company.ShownCompanies;
import io.github.akolpako.jobscrawler.application.port.in.review.Review;
import io.github.akolpako.jobscrawler.domain.place.CityPlaces;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * The review: the lists of the Review screen with every row, the last collect run per source and the
 * applications.
 *
 * @param criteriaVersion the active version; {@code null} until criteria are saved
 * @param lists           the bands, the watch list, the possible duplicates, then the vacancies rejected lately
 * @param dedupThreshold  the similarity from which postings on two sites merge on their own, from above 0 to 1
 */
record ReviewResponse(
        @Nullable Integer criteriaVersion,
        List<ReviewListBody> lists,
        double dedupThreshold,
        List<RunResponse> lastCollects,
        ReviewApplicationsBody applications) {

    /**
     * @param places    what the city of each vacancy of the lists stands for, by vacancy id
     * @param companies the names of the companies of the vacancies of the lists
     */
    static ReviewResponse from(Review review, Map<String, CityPlaces> places, ShownCompanies companies) {
        return new ReviewResponse(
                review.criteriaVersion(),
                Stream.concat(
                                review.lists().stream().map(list -> ReviewListBody.from(list, places, companies)),
                                Stream.of(
                                        ReviewListBody.from(review.duplicates(), places, companies),
                                        ReviewListBody.from(review.rejected(), places, companies)))
                        .toList(),
                review.duplicates().threshold(),
                review.lastCollects().stream().map(RunResponse::from).toList(),
                new ReviewApplicationsBody(review.applicationsThisMonth(), review.applicationsTotal()));
    }
}
