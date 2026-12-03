package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationStage;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.Waiting;
import io.github.akolpako.jobscrawler.application.vacancy.VacancyChanges;
import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The vacancies a stage may hand out. A vacancy waiting for the rating cannot be rated when it passed the hard
 * filters with other criteria than the active ones ({@link Vacancy#rate}): it is not handed out.
 */
final class StageQueue {

    /** Freshest first, as {@link VacancyRepository#findWaiting} orders. */
    private static final Comparator<Vacancy> FRESHEST_FIRST = Comparator.comparing(
                    Vacancy::postedAt, Comparator.nullsLast(Comparator.reverseOrder()))
            .thenComparing(Vacancy::discoveredAt, Comparator.reverseOrder())
            .thenComparing(StageQueue::idOf, Comparator.reverseOrder());

    private final VacancyRepository vacancies;

    StageQueue(VacancyRepository vacancies) {
        this.vacancies = vacancies;
    }

    /**
     * The first {@code limit} waiting vacancies of the stage without a live lease, freshest first; for the rating
     * also the other waiting vacancies of their companies, which a rating batch takes together. Before, a rating
     * sends back to the hard filters every vacancy it cannot rate.
     */
    List<Vacancy> takeable(EvaluationStage stage, CriteriaVersion active, Instant now, int limit) {
        Waiting waiting = new Waiting(stage.queue(), active.version(), now);
        if (stage == EvaluationStage.FILTER) {
            return vacancies.findWaiting(waiting, limit);
        }
        vacancies.findWaitingScreenedWithOther(waiting).forEach(found -> refilter(found, active, now));
        List<Vacancy> first = vacancies.findWaiting(waiting, limit);
        List<String> companyIds = first.stream()
                .map(Vacancy::companyId)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<String, Vacancy> byId = new LinkedHashMap<>();
        first.forEach(vacancy -> byId.put(idOf(vacancy), vacancy));
        vacancies
                .findWaitingOfCompanies(waiting, companyIds)
                .forEach(vacancy -> byId.putIfAbsent(idOf(vacancy), vacancy));
        return byId.values().stream()
                .filter(vacancy -> !filteredWithOther(vacancy, active))
                .sorted(FRESHEST_FIRST)
                .toList();
    }

    /**
     * Whether no waiting vacancy would go into a batch: each is leased, or, for the rating, goes back to the hard
     * filters. Reads only, so that a look at the activity changes no vacancy.
     */
    boolean nothingToHandOut(EvaluationStage stage, CriteriaVersion active, Instant now) {
        Waiting waiting = new Waiting(stage.queue(), active.version(), now);
        if (stage == EvaluationStage.FILTER) {
            return vacancies.findWaiting(waiting, 1).isEmpty();
        }
        return !vacancies.anyWaitingScreenedWithSame(waiting);
    }

    private static boolean filteredWithOther(Vacancy vacancy, CriteriaVersion active) {
        Integer filteredWith = vacancy.evaluation().findCriteriaVersion().orElse(null);
        return filteredWith == null || filteredWith != active.version();
    }

    /**
     * Sends a vacancy waiting for the rating back to the hard filters when it passed them with other criteria: the
     * criteria changed without sending it back, because the user chose so or it is older than
     * {@code reevaluateDays}.
     */
    private void refilter(Vacancy found, CriteriaVersion active, Instant now) {
        VacancyChanges.change(
                vacancies,
                found,
                vacancy -> vacancy.status() == EvaluationStage.RATING.queue()
                        && !vacancy.leased(now, active.version())
                        && filteredWithOther(vacancy, active),
                vacancy -> vacancy.returnToEvaluation(Actor.SYSTEM, now));
    }

    private static String idOf(Vacancy vacancy) {
        return Objects.requireNonNull(vacancy.id(), "stored vacancy has no id");
    }
}
