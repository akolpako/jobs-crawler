package io.github.akolpako.jobscrawler.adapter.in.rest.duplicate;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.adapter.in.rest.vacancy.VacancyPlaceBody;
import io.github.akolpako.jobscrawler.adapter.in.rest.vacancy.VacancySourceBody;
import io.github.akolpako.jobscrawler.domain.place.CityPlaces;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A vacancy of a pair or a group, in short: what tells two postings apart.
 *
 * @param places         the places its city stands for; empty while the spelling is not recognised or means remote
 *                       work
 * @param remoteSpelling the key of the spelling of its city when it means remote work; {@code null} otherwise
 * @param noPlaceSpelling the key of the spelling of its city when the user decided it gets no place; {@code null}
 *                        otherwise
 * @param postedAt       the earliest date of its sources; {@code null} when no site gave one
 */
record DuplicateVacancyBody(
        String id,
        String role,
        @Nullable String company,
        @Nullable String companyId,
        @Nullable String city,
        List<VacancyPlaceBody> places,
        @Nullable String remoteSpelling,
        @Nullable String noPlaceSpelling,
        @KeysOf(VacancyStatus.class) String status,
        List<VacancySourceBody> sources,
        @Nullable LocalDate postedAt,
        Instant discoveredAt) {

    static DuplicateVacancyBody from(Vacancy vacancy, CityPlaces places) {
        return new DuplicateVacancyBody(
                Objects.requireNonNull(vacancy.id(), "stored vacancy has no id"),
                vacancy.role(),
                vacancy.company(),
                vacancy.companyId(),
                vacancy.city(),
                VacancyPlaceBody.listOf(places),
                VacancyPlaceBody.remoteSpelling(places),
                VacancyPlaceBody.noPlaceSpelling(places),
                ApiKeys.of(vacancy.status()),
                vacancy.sources().stream().map(VacancySourceBody::from).toList(),
                vacancy.postedAt(),
                vacancy.discoveredAt());
    }
}
