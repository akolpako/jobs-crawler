package io.github.akolpako.jobscrawler.adapter.in.rest.review;

import io.github.akolpako.jobscrawler.application.port.in.place.LocateVacanciesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.VacancyCity;
import io.github.akolpako.jobscrawler.application.port.in.review.Review;
import io.github.akolpako.jobscrawler.application.port.in.review.ReviewUseCase;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.util.Objects;
import java.util.stream.Stream;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The lists of the Review screen. Nothing here changes data. */
@RestController
@RequestMapping("/api")
class ReviewController {

    private final ReviewUseCase review;
    private final LocateVacanciesUseCase places;

    ReviewController(ReviewUseCase review, LocateVacanciesUseCase places) {
        this.review = review;
        this.places = places;
    }

    @GetMapping("/review")
    ReviewResponse review() {
        Review lists = review.review();
        return ReviewResponse.from(
                lists,
                places.placesOf(vacanciesOf(lists)
                        .map(vacancy -> new VacancyCity(
                                Objects.requireNonNull(vacancy.id(), "stored vacancy has no id"),
                                vacancy.city(),
                                vacancy.placeIds()))
                        .toList()));
    }

    private static Stream<Vacancy> vacanciesOf(Review review) {
        return Stream.of(
                        review.lists().stream()
                                .flatMap(list -> list.rows().stream())
                                .map(Review.ReviewRow::vacancy),
                        review.duplicates().pairs().stream()
                                .flatMap(pair -> Stream.of(pair.vacancy(), pair.original())),
                        review.rejected().rows().stream().map(Review.ReviewRow::vacancy))
                .flatMap(vacancies -> vacancies)
                .distinct();
    }
}
