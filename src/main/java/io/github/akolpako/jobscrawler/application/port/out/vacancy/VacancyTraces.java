package io.github.akolpako.jobscrawler.application.port.out.vacancy;

import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Reads stored vacancies without their texts, for counting. */
public interface VacancyTraces {

    /** Every stored vacancy in any status, in no particular order. */
    List<VacancyTrace> findAllTraces();

    /** The stored vacancies in {@code statuses}, in no particular order. */
    List<VacancyTrace> findTraces(Set<VacancyStatus> statuses);

    /** How many vacancies are stored in each status; a status without vacancies is absent. */
    Map<VacancyStatus, Integer> countEachStatus();

    /**
     * How many {@code filtered} vacancies failed each list of hard rules, by the keys of the rules in their stored
     * order; a vacancy without rules counts under the empty list. Those rejected by their card belong to the collect
     * stage and are not counted, see {@link #countFilteredByCard}.
     */
    Map<List<String>, Integer> countFilteredByRules();

    /** How many {@code filtered} vacancies were rejected by their card, before their text was downloaded. */
    int countFilteredByCard();

    /** Those of {@code ids} that a stored vacancy has. */
    Set<String> findStoredIds(Collection<String> ids);

    /**
     * How many vacancies, now {@code rejected}, were rejected for each reason after {@code since}, by the key of the
     * reason.
     */
    Map<String, Integer> countRejectionsSince(Instant since);

    /** The {@code other} marks of vacancies whose evaluation last changed after {@code since}. */
    List<OtherMark> findOtherMarksSince(Instant since);
}
