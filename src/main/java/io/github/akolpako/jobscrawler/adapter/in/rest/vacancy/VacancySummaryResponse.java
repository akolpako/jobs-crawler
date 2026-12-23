package io.github.akolpako.jobscrawler.adapter.in.rest.vacancy;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.application.port.in.company.ShownCompanies;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.EvaluationWords;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancySummary;
import io.github.akolpako.jobscrawler.domain.evaluation.Rating;
import io.github.akolpako.jobscrawler.domain.place.CityPlaces;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * A vacancy in a list: no text and no history.
 *
 * @param company        the name of its stored company; the name the site gave while it is linked to none, and
 *                       {@code null} when the posting hides the employer
 * @param places         the places its city stands for; empty while the spelling of the city is not recognised or
 *                       means remote work
 * @param remoteSpelling the key of the spelling of its city when it means remote work; {@code null} otherwise
 * @param noPlaceSpelling the key of the spelling of its city when the user decided it gets no place; {@code null}
 *                        otherwise
 * @param postedAt       the earliest date of its sources
 * @param group          the band of the score; {@code null} until rated
 * @param score          the score from 0 to 100; {@code null} until rated
 * @param rules          the hard rules that filtered it out; empty otherwise
 * @param rulesFound     what the vacancy shows for the rules that filtered it out, in a few words, by rule key; a rule
 *                       the rater gave no words for is not in it, empty for a vacancy not filtered out
 * @param titleMatch     the fail word that rejected the title; {@code null} otherwise
 * @param breakdown      the score and its parts, {@code +2 Role scope; -1 Commute = 1, 58/100}, by the criteria
 *                       version it was rated by; {@code null} without a score
 * @param watched        the vacancy is on the watch list
 * @param closedAt       when it was closed; {@code null} unless it is {@code closed}
 * @param plus           the rating's pluses, as in its review row; empty until rated
 * @param minus          the rating's minuses, the server's ones included, as in its review row; empty until rated
 * @param marks          the agent's marks in words, the ones its review row counts; empty when there are none
 * @param shortlistedAt  when the user last shortlisted it, also after they took that back; {@code null} when they never
 *                       did
 */
record VacancySummaryResponse(
        String id,
        @Nullable String company,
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
        @Nullable String group,
        @Nullable Integer score,
        @Nullable String breakdown,
        List<String> rules,
        Map<String, String> rulesFound,
        @Nullable String titleMatch,
        boolean watched,
        @Nullable Instant closedAt,
        List<JudgedRuleBody> plus,
        List<JudgedRuleBody> minus,
        List<String> marks,
        @Nullable Instant shortlistedAt) {

    static VacancySummaryResponse from(
            VacancySummary vacancy, CityPlaces places, EvaluationWords words, ShownCompanies companies) {
        Rating rating = vacancy.rating();
        return new VacancySummaryResponse(
                vacancy.id(),
                companies.nameOf(vacancy.companyId(), vacancy.company()),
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
                vacancy.group(),
                vacancy.score(),
                words.breakdown(),
                vacancy.ruleKeys(),
                vacancy.rulesFound(),
                vacancy.titleMatch(),
                vacancy.watched(),
                vacancy.closedAt(),
                JudgedRuleBody.listOf(words.plus(), rating, Rating::foundOfPlus),
                JudgedRuleBody.listOf(words.minus(), rating, Rating::foundOfMinus),
                words.marks(),
                vacancy.shortlistedAt());
    }
}
