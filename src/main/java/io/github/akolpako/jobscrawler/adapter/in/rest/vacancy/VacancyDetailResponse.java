package io.github.akolpako.jobscrawler.adapter.in.rest.vacancy;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.application.port.in.company.ShownCompanies;
import io.github.akolpako.jobscrawler.domain.evaluation.Evaluation;
import io.github.akolpako.jobscrawler.domain.place.CityPlaces;
import io.github.akolpako.jobscrawler.domain.vacancy.ClosedReason;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyState;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * The vacancy with everything stored about it.
 *
 * @param company         the name of its stored company; the name the site gave while it is linked to none, and
 *                        {@code null} when the posting hides the employer
 * @param postedCompany   the name the site gave when it differs from {@code company}, case ignored; {@code null}
 *                        otherwise
 * @param places          the places its city stands for; empty while the spelling of the city is not recognised or
 *                        means remote work
 * @param remoteSpelling  the key of the spelling of its city when it means remote work; {@code null} otherwise
 * @param noPlaceSpelling the key of the spelling of its city when the user decided it gets no place; {@code null}
 *                        otherwise
 * @param text            {@code null} until the text is downloaded
 * @param translation     the agent's translation of the text; {@code null} until it made one
 * @param filter          {@code null} until the hard rules judged it
 * @param marks           the agent's marks: keys of hard rules, {@code other} with the agent's text
 * @param flags           keys of the server's system flags
 * @param rating          {@code null} until rated
 * @param criteriaVersion {@code null} until evaluated
 * @param evaluatedAt     {@code null} until evaluated
 * @param rejectReason    a reject reason key; {@code null} unless the user rejected it
 * @param rejectLabel     the label of the reason as it was when the user rejected it; {@code null} unless rejected,
 *                        and for vacancies rejected before labels
 * @param preparation     {@code null} until the application is prepared
 * @param launchId        the start of the collector that found it; {@code null} for older vacancies
 * @param duplicateOf     the vacancy it may repeat; {@code null} when none was found or the user said it is none
 * @param watched         the vacancy is on the watch list
 * @param mergedInto      the vacancy it is merged into; {@code null} unless {@code merged}
 * @param closedReason    why it is closed: {@code taken_down} when the site no longer shows it, {@code unseen} when no
 *                        search showed it for {@value io.github.akolpako.jobscrawler.domain.vacancy.UnseenPeriod#DAYS}
 *                        days of searches; {@code null} unless {@code closed}
 * @param lease           the last evaluation batch that took it; {@code null} when none did or the batch was
 *                        submitted. It may have run out: compare {@code expiresAt} with the clock
 */
record VacancyDetailResponse(
        String id,
        @Nullable String company,
        @Nullable String postedCompany,
        @Nullable String companyId,
        String role,
        @Nullable String city,
        List<VacancyPlaceBody> places,
        @Nullable String remoteSpelling,
        @Nullable String noPlaceSpelling,
        @KeysOf(VacancyStatus.class) String status,
        List<VacancySourceBody> sources,
        AttrsBody attrs,
        @Nullable LocalDate postedAt,
        @Nullable String text,
        @Nullable TranslationBody translation,
        @Nullable FilterBody filter,
        @Nullable RatingBody rating,
        List<MarkBody> marks,
        List<String> flags,
        @Nullable Integer criteriaVersion,
        @Nullable Instant evaluatedAt,
        @Nullable String rejectReason,
        @Nullable String rejectLabel,
        @Nullable String titleMatch,
        @Nullable PreparationBody preparation,
        @Nullable String launchId,
        @Nullable LeaseBody lease,
        @Nullable DuplicateLinkBody duplicateOf,
        boolean watched,
        @Nullable String mergedInto,
        @KeysOf(ClosedReason.class) @Nullable String closedReason,
        List<NoteBody> decisions,
        List<ChangeBody> history) {

    static VacancyDetailResponse from(Vacancy vacancy, CityPlaces places, ShownCompanies companies) {
        Evaluation evaluation = vacancy.evaluation();
        return new VacancyDetailResponse(
                Objects.requireNonNull(vacancy.id(), "stored vacancy has no id"),
                companies.nameOf(vacancy.companyId(), vacancy.company()),
                companies.postedOf(vacancy.companyId(), vacancy.company()),
                vacancy.companyId(),
                vacancy.role(),
                vacancy.city(),
                VacancyPlaceBody.listOf(places),
                VacancyPlaceBody.remoteSpelling(places),
                VacancyPlaceBody.noPlaceSpelling(places),
                ApiKeys.of(vacancy.status()),
                vacancy.sources().stream().map(VacancySourceBody::from).toList(),
                AttrsBody.from(vacancy.attrs()),
                vacancy.postedAt(),
                vacancy.text(),
                TranslationBody.from(vacancy.translation()),
                FilterBody.from(evaluation.findFilter().orElse(null)),
                RatingBody.from(evaluation.findRating().orElse(null)),
                evaluation.marks().stream()
                        .map(mark -> new MarkBody(mark.key(), mark.text()))
                        .toList(),
                evaluation.flags(),
                evaluation.findCriteriaVersion().orElse(null),
                evaluation.findEvaluatedAt().orElse(null),
                vacancy.rejection().map(VacancyState.Rejected::reason).orElse(null),
                vacancy.rejection().map(VacancyState.Rejected::label).orElse(null),
                vacancy.titleMatch().orElse(null),
                PreparationBody.from(vacancy.preparation().orElse(null)),
                vacancy.launchId(),
                LeaseBody.from(vacancy.lease()),
                DuplicateLinkBody.from(vacancy.duplicateOf()),
                vacancy.watched(),
                vacancy.mergedInto().orElse(null),
                vacancy.closedReason().map(ApiKeys::of).orElse(null),
                vacancy.decisions().stream().map(NoteBody::from).toList(),
                vacancy.history().stream().map(ChangeBody::from).toList());
    }
}
