package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.port.out.evaluation.CriteriaRepository;
import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import io.github.akolpako.jobscrawler.domain.vacancy.CardAdvice;
import io.github.akolpako.jobscrawler.domain.vacancy.CardMark;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The order texts are downloaded in: the vacancies a check of the card put off go last, freshest first on both sides of
 * that line. A {@link CardAdvice#LATER} under criteria that filtered differently from the active ones no longer puts a
 * vacancy off.
 */
final class TextOrder {

    private static final Comparator<SourceVacancy> FRESHEST_FIRST =
            Comparator.comparing(SourceVacancy::postedAt, Comparator.nullsLast(Comparator.reverseOrder()));

    private final CriteriaRepository criteria;

    TextOrder(CriteriaRepository criteria) {
        this.criteria = criteria;
    }

    List<SourceVacancy> sort(List<SourceVacancy> waiting) {
        Optional<CriteriaVersion> active = criteria.findActive();
        Map<Integer, Boolean> current = new HashMap<>();
        Comparator<SourceVacancy> putOffLast = Comparator.comparing(pending -> pending.vacancy()
                .cardMark()
                .filter(mark -> putsOff(mark, active, current))
                .isPresent());
        return waiting.stream().sorted(putOffLast.thenComparing(FRESHEST_FIRST)).toList();
    }

    /** @param current whether a version filters like the active one, filled here to read each version once */
    private boolean putsOff(CardMark mark, Optional<CriteriaVersion> active, Map<Integer, Boolean> current) {
        return switch (mark) {
            case CardMark.UserReturned _ -> false;
            case CardMark.Judged judged ->
                judged.advice() == CardAdvice.LATER
                        && active.isPresent()
                        && current.computeIfAbsent(
                                judged.criteriaVersion(), version -> filtersAs(version, active.get()));
        };
    }

    private boolean filtersAs(int version, CriteriaVersion active) {
        return version == active.version()
                || criteria.findByVersion(version)
                        .filter(judged -> judged.criteria().sameFilterAs(active.criteria()))
                        .isPresent();
    }
}
