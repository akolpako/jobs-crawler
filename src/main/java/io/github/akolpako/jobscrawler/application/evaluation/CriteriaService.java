package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.CriteriaSaved;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.ManageCriteriaUseCase;
import io.github.akolpako.jobscrawler.application.port.in.shared.SettingsNotConfiguredException;
import io.github.akolpako.jobscrawler.application.port.out.config.SettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CriteriaRepository;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.DuplicateCriteriaVersionException;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.EvaluatedVacancy;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import io.github.akolpako.jobscrawler.application.vacancy.VacancyChanges;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;

/**
 * A vacancy's age for reevaluation is its earliest publication date; one without a date counts from the day it was
 * stored. A new version is stored first; the vacancies it sends back are then changed one at a time, each read again
 * and skipped when it is no longer due.
 */
public class CriteriaService implements ManageCriteriaUseCase {

    private static final List<VacancyStatus> EVALUATED =
            List.of(VacancyStatus.PASSED, VacancyStatus.NEW, VacancyStatus.FILTERED);

    private final CriteriaRepository criteria;
    private final SettingsRepository settings;
    private final VacancyRepository vacancies;
    private final PipelineClock clock;

    public CriteriaService(
            CriteriaRepository criteria,
            SettingsRepository settings,
            VacancyRepository vacancies,
            PipelineClock clock) {
        this.criteria = criteria;
        this.settings = settings;
        this.vacancies = vacancies;
        this.clock = clock;
    }

    @Override
    public Optional<CriteriaVersion> active() {
        return criteria.findActive();
    }

    @Override
    public List<CriteriaVersion> versions() {
        return criteria.findAll();
    }

    @Override
    public int reevaluationCount() {
        int next = criteria.findActive().map(CriteriaVersion::version).orElse(0) + 1;
        return dueIds(next, reevaluateDays()).size();
    }

    @Override
    public int reevaluationCount(Criteria changed, int reevaluateDays) {
        CriteriaVersion active = criteria.findActive().orElse(null);
        if (active == null || active.criteria().sameRulesAs(changed)) {
            return 0;
        }
        return dueIds(active.version() + 1, reevaluateDays).size();
    }

    @Override
    public CriteriaSaved save(Criteria changed, boolean reevaluate) {
        return save(criteria.findActive().orElse(null), changed, reevaluate, reevaluateDays());
    }

    @Override
    public CriteriaSaved save(Criteria changed, int reevaluateDays) {
        return save(criteria.findActive().orElse(null), changed, true, reevaluateDays);
    }

    @Override
    public CriteriaSaved saveOver(int over, Criteria changed, boolean reevaluate) {
        CriteriaVersion active = criteria.findActive().orElse(null);
        if ((active == null ? 0 : active.version()) != over) {
            throw new ConcurrentUpdateException(StoreRefusal.CRITERIA_CHANGED.with());
        }
        try {
            return save(active, changed, reevaluate, reevaluateDays());
        } catch (DuplicateCriteriaVersionException e) {
            throw new ConcurrentUpdateException(StoreRefusal.CRITERIA_SAVED_FIRST.with(), e);
        }
    }

    /** @param active {@code null} before the first save */
    private CriteriaSaved save(
            @Nullable CriteriaVersion active, Criteria changed, boolean reevaluate, int reevaluateDays) {
        Instant now = clock.now();
        CriteriaVersion version = active == null ? CriteriaVersion.first(changed, now) : active.next(changed, now);
        Predicate<Vacancy> due = due(version.version(), reevaluateDays);
        criteria.insert(version);
        if (active != null && active.criteria().sameRulesAs(changed)) {
            return new CriteriaSaved(version, 0, adopt(version));
        }
        if (!reevaluate) {
            return new CriteriaSaved(version, 0, 0);
        }
        int returned = 0;
        for (String id : dueIds(version.version(), reevaluateDays)) {
            if (VacancyChanges.change(vacancies, id, due, vacancy -> vacancy.returnToEvaluation(Actor.SYSTEM, now))) {
                returned++;
            }
        }
        return new CriteriaSaved(version, returned, 0);
    }

    @Override
    public int scoreUnscored() {
        Map<Integer, Optional<CriteriaVersion>> versions = new HashMap<>();
        int scored = 0;
        for (String id : vacancies.findUnscoredIds()) {
            Vacancy found = vacancies.findById(id).orElse(null);
            Integer ratedWith = found == null
                    ? null
                    : found.evaluation().findCriteriaVersion().orElse(null);
            if (found == null || ratedWith == null || !found.unscored()) {
                continue;
            }
            Optional<CriteriaVersion> version = versions.computeIfAbsent(ratedWith, criteria::findByVersion);
            if (version.isPresent()
                    && VacancyChanges.change(
                            vacancies, found, Vacancy::unscored, vacancy -> vacancy.adoptCriteria(version.get()))) {
                scored++;
            }
        }
        return scored;
    }

    /**
     * Moves every vacancy evaluated with criteria of the same rules as {@code version} over to it, one at a time.
     *
     * @return how many moved
     */
    private int adopt(CriteriaVersion version) {
        Map<Integer, Boolean> sameRules = new HashMap<>();
        Function<Integer, Boolean> sameAs = v -> criteria.findByVersion(v)
                .map(old -> old.criteria().sameRulesAs(version.criteria()))
                .orElse(false);
        Predicate<Vacancy> older = vacancy -> {
            Integer evaluatedWith = vacancy.evaluation().findCriteriaVersion().orElse(null);
            return evaluatedWith != null
                    && evaluatedWith < version.version()
                    && sameRules.computeIfAbsent(evaluatedWith, sameAs);
        };
        int moved = 0;
        for (EvaluatedVacancy found :
                vacancies.findEvaluatedBefore(List.of(VacancyStatus.values()), version.version())) {
            if (sameRules.computeIfAbsent(found.criteriaVersion(), sameAs)
                    && VacancyChanges.change(vacancies, found.id(), older, vacancy -> vacancy.adoptCriteria(version))) {
                moved++;
            }
        }
        return moved;
    }

    /** The vacancies a save of {@code version} sends back, as far as a read without their texts tells. */
    private List<String> dueIds(int version, int reevaluateDays) {
        LocalDate oldest = oldestDue(reevaluateDays);
        ZoneId zone = clock.zone();
        return vacancies.findEvaluatedBefore(EVALUATED, version).stream()
                .filter(found -> !found.postedOn(zone).isBefore(oldest))
                .map(EvaluatedVacancy::id)
                .toList();
    }

    private int reevaluateDays() {
        return settings.find().orElseThrow(SettingsNotConfiguredException::new).reevaluateDays();
    }

    private LocalDate oldestDue(int reevaluateDays) {
        return LocalDate.ofInstant(clock.now(), clock.zone()).minusDays(reevaluateDays);
    }

    /** Whether a save of {@code version} sends an evaluated vacancy back. */
    private Predicate<Vacancy> due(int version, int reevaluateDays) {
        ZoneId zone = clock.zone();
        LocalDate oldest = oldestDue(reevaluateDays);
        Predicate<Vacancy> evaluated = vacancy -> EVALUATED.contains(vacancy.status());
        return evaluated
                .and(vacancy -> !vacancy.companyBlocked())
                .and(vacancy -> {
                    Integer evaluatedWith =
                            vacancy.evaluation().findCriteriaVersion().orElse(null);
                    return evaluatedWith != null && evaluatedWith < version;
                })
                .and(vacancy -> !EvaluatedVacancy.postedOn(vacancy.postedAt(), vacancy.discoveredAt(), zone)
                        .isBefore(oldest));
    }
}
