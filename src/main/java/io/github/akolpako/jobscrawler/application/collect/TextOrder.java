package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.port.out.evaluation.CriteriaRepository;
import io.github.akolpako.jobscrawler.domain.vacancy.CardAdvice;
import io.github.akolpako.jobscrawler.domain.vacancy.CardMark;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * The order texts are downloaded in: the vacancies a check of the card put off go last, freshest first on both sides of
 * that line. A {@link CardAdvice#LATER} under criteria that filtered differently from the active ones no longer puts a
 * vacancy off.
 */
final class TextOrder {

    static final Comparator<SourceVacancy> FRESHEST_FIRST =
            Comparator.comparing(SourceVacancy::postedAt, Comparator.nullsLast(Comparator.reverseOrder()));

    private final CriteriaRepository criteria;

    TextOrder(CriteriaRepository criteria) {
        this.criteria = criteria;
    }

    List<SourceVacancy> sort(List<SourceVacancy> waiting) {
        Optional<ActiveFilter> active = ActiveFilter.read(criteria);
        Comparator<SourceVacancy> putOffLast = Comparator.comparing(pending -> pending.vacancy()
                .cardMark()
                .filter(mark -> putsOff(mark, active))
                .isPresent());
        return waiting.stream().sorted(putOffLast.thenComparing(FRESHEST_FIRST)).toList();
    }

    private static boolean putsOff(CardMark mark, Optional<ActiveFilter> active) {
        return switch (mark) {
            case CardMark.UserReturned _ -> false;
            case CardMark.Judged judged ->
                judged.advice() == CardAdvice.LATER
                        && active.filter(filter -> filter.filtersAs(judged.criteriaVersion()))
                                .isPresent();
        };
    }
}
