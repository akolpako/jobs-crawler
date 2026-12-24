package io.github.akolpako.jobscrawler.adapter.in.rest.review;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.adapter.in.rest.vacancy.VacancyPlaceBody;
import io.github.akolpako.jobscrawler.adapter.in.rest.vacancy.VacancySourceBody;
import io.github.akolpako.jobscrawler.application.port.in.review.Review.DuplicatePair;
import io.github.akolpako.jobscrawler.domain.place.CityPlaces;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * The earlier vacancy a row of the possible duplicates may repeat.
 *
 * @param company    {@code null} when the posting hides the employer
 * @param places     the places its city stands for; empty while the spelling of the city is not recognised or
 *                   means remote work
 * @param remoteSpelling the key of the spelling of its city when it means remote work; {@code null} otherwise
 * @param noPlaceSpelling the key of the spelling of its city when the user decided it gets no place; {@code null}
 *                        otherwise
 * @param similarity of the two texts, from 0 to 1
 */
record DuplicateBody(
        String id,
        String role,
        @Nullable String company,
        @Nullable String city,
        List<VacancyPlaceBody> places,
        @Nullable String remoteSpelling,
        @Nullable String noPlaceSpelling,
        @KeysOf(VacancyStatus.class) String status,
        @Nullable LocalDate postedAt,
        List<VacancySourceBody> sources,
        double similarity) {

    static DuplicateBody from(DuplicatePair pair, CityPlaces places) {
        Vacancy original = pair.original();
        return new DuplicateBody(
                Objects.requireNonNull(original.id(), "stored vacancy has no id"),
                original.role(),
                original.company(),
                original.city(),
                VacancyPlaceBody.listOf(places),
                VacancyPlaceBody.remoteSpelling(places),
                VacancyPlaceBody.noPlaceSpelling(places),
                ApiKeys.of(original.status()),
                original.postedAt(),
                original.sources().stream().map(VacancySourceBody::from).toList(),
                pair.link().similarity());
    }
}
