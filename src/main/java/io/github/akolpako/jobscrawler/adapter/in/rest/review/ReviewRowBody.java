package io.github.akolpako.jobscrawler.adapter.in.rest.review;

import io.github.akolpako.jobscrawler.adapter.in.rest.company.RedFlagBody;
import io.github.akolpako.jobscrawler.adapter.in.rest.vacancy.AttrsBody;
import io.github.akolpako.jobscrawler.adapter.in.rest.vacancy.JudgedRuleBody;
import io.github.akolpako.jobscrawler.adapter.in.rest.vacancy.VacancyPlaceBody;
import io.github.akolpako.jobscrawler.adapter.in.rest.vacancy.VacancySourceBody;
import io.github.akolpako.jobscrawler.application.port.in.company.ShownCompanies;
import io.github.akolpako.jobscrawler.application.port.in.review.Review.DuplicatePair;
import io.github.akolpako.jobscrawler.application.port.in.review.Review.ReviewRow;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.evaluation.Rating;
import io.github.akolpako.jobscrawler.domain.evaluation.Score;
import io.github.akolpako.jobscrawler.domain.place.CityPlaces;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A vacancy waiting for the user's decision, or one the user rejected lately.
 *
 * @param company  the name of its stored company; the name the site gave while it is linked to none, and
 *                 {@code null} when the posting hides the employer
 * @param places   the places its city stands for; empty while the spelling of the city is not recognised or means
 *                 remote work
 * @param remoteSpelling the key of the spelling of its city when it means remote work; {@code null} otherwise
 * @param noPlaceSpelling the key of the spelling of its city when the user decided it gets no place; {@code null}
 *                        otherwise
 * @param group    the band; {@code null} without a rating, which does not happen in a list
 * @param raw      the sum of the weights of {@code plus} and {@code minus}; {@code null} for a rating stored without a
 *                 score
 * @param score    from 0 to 100; {@code null} for a rating stored without a score
 * @param breakdown the score and its parts, {@code +2 Role scope; -1 Commute = 1, 58/100}; {@code null} for a rating
 *                 stored without a score
 * @param summary  {@code null} without a rating
 * @param redFlags the company's red flags that count today
 * @param watched  the vacancy is on the watch list
 * @param companyWatched its company is on the watch list
 * @param duplicate the earlier vacancy this one may repeat; {@code null} outside the possible duplicates
 * @param rejection why and when the user turned it down; {@code null} outside the list of rejected vacancies
 */
record ReviewRowBody(
        String id,
        String role,
        @Nullable String company,
        @Nullable String companyId,
        @Nullable String city,
        List<VacancyPlaceBody> places,
        @Nullable String remoteSpelling,
        @Nullable String noPlaceSpelling,
        @Nullable LocalDate postedAt,
        List<VacancySourceBody> sources,
        AttrsBody attrs,
        @Nullable String group,
        @Nullable Integer raw,
        @Nullable Integer score,
        @Nullable String breakdown,
        List<JudgedRuleBody> plus,
        List<JudgedRuleBody> minus,
        List<ReviewFlagBody> flags,
        @Nullable String summary,
        List<RedFlagBody> redFlags,
        boolean watched,
        boolean companyWatched,
        @Nullable DuplicateBody duplicate,
        @Nullable RejectionBody rejection) {

    /**
     * @param places    what the city of each vacancy stands for, by vacancy id
     * @param companies the names of the companies of the vacancies
     */
    static ReviewRowBody from(ReviewRow row, Map<String, CityPlaces> places, ShownCompanies companies) {
        return from(row, places, companies, null);
    }

    /** A row of the possible duplicates: the later vacancy with the earlier one, no rating parts. */
    static ReviewRowBody from(DuplicatePair pair, Map<String, CityPlaces> places, ShownCompanies companies) {
        return from(
                new ReviewRow(pair.vacancy(), null, List.of(), List.of(), List.of(), List.of()),
                places,
                companies,
                DuplicateBody.from(pair, placesOf(pair.original(), places)));
    }

    /** What the city of a listed vacancy stands for. */
    static CityPlaces placesOf(Vacancy vacancy, Map<String, CityPlaces> places) {
        return places.getOrDefault(
                Objects.requireNonNull(vacancy.id(), "stored vacancy has no id"), CityPlaces.UNRECOGNISED);
    }

    private static ReviewRowBody from(
            ReviewRow row,
            Map<String, CityPlaces> places,
            ShownCompanies companies,
            @Nullable DuplicateBody duplicate) {
        Vacancy vacancy = row.vacancy();
        CityPlaces located = placesOf(vacancy, places);
        Rating rating = vacancy.evaluation().findRating().orElse(null);
        Company company = row.company();
        Score scored = rating == null ? null : rating.score();
        return new ReviewRowBody(
                Objects.requireNonNull(vacancy.id(), "stored vacancy has no id"),
                vacancy.role(),
                companies.nameOf(vacancy.companyId(), vacancy.company()),
                vacancy.companyId(),
                vacancy.city(),
                VacancyPlaceBody.listOf(located),
                VacancyPlaceBody.remoteSpelling(located),
                VacancyPlaceBody.noPlaceSpelling(located),
                vacancy.postedAt(),
                vacancy.sources().stream().map(VacancySourceBody::from).toList(),
                AttrsBody.from(vacancy.attrs()),
                rating == null ? null : rating.group(),
                scored == null ? null : scored.raw(),
                scored == null ? null : scored.value(),
                row.breakdown(),
                JudgedRuleBody.listOf(row.plus(), rating, Rating::foundOfPlus),
                JudgedRuleBody.listOf(row.minus(), rating, Rating::foundOfMinus),
                row.flags().stream()
                        .map(flag -> new ReviewFlagBody(flag.key(), flag.label(), flag.system(), flag.unclear()))
                        .toList(),
                rating == null ? null : rating.summary(),
                row.redFlags().stream().map(RedFlagBody::from).toList(),
                vacancy.watched(),
                company != null && company.watched(),
                duplicate,
                RejectionBody.of(vacancy));
    }
}
