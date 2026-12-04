package io.github.akolpako.jobscrawler.application.duplicate;

import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.application.vacancy.VacancyChanges;
import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateRefusal;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.time.Instant;
import java.util.Objects;

/**
 * Merges a vacancy into another one that is the same vacancy: one write of the merged vacancy, nothing moves and
 * nothing is removed ({@link Vacancy#mergeInto}). A merge into a merged vacancy goes to its primary. A primary merged
 * away hands its merged vacancies over to the new primary one by one first, and once more after its own write for
 * those merged into it meanwhile; each step is safe to repeat, so a merge cut short is finished by calling it again.
 */
public final class VacancyMerge {

    private final VacancyRepository vacancies;
    private final VacancyGroups groups;

    public VacancyMerge(VacancyRepository vacancies) {
        this.vacancies = vacancies;
        this.groups = new VacancyGroups(vacancies);
    }

    /**
     * @param duplicate the vacancy to merge, as read: it is written only while it is stored with that version
     * @return the primary it is merged into, as read
     * @throws UnknownVacancyException    when vacancy {@code intoId} or its primary is not stored
     * @throws InvalidValueException      when {@code intoId} is the duplicate or a vacancy merged into it
     * @throws IllegalTransitionException when the user works on {@code duplicate}
     * @throws ConcurrentUpdateException  when {@code duplicate} changed since it was read
     */
    public Vacancy merge(Vacancy duplicate, String intoId, Actor by, Instant now) {
        String duplicateId = Objects.requireNonNull(duplicate.id(), "duplicate is not stored");
        Vacancy primary = groups.primaryOf(read(intoId));
        String primaryId = Objects.requireNonNull(primary.id(), "stored vacancy has no id");
        if (primaryId.equals(duplicateId)) {
            throw new InvalidValueException(
                    intoId.equals(duplicateId)
                            ? DuplicateRefusal.SELF_MERGE.with(duplicateId)
                            : DuplicateRefusal.MERGE_INTO_OWN_DUPLICATE.with(duplicateId, intoId));
        }
        duplicate.mergeInto(primaryId, by, now);
        handOver(duplicateId, primaryId, by, now);
        vacancies.update(duplicate);
        handOver(duplicateId, primaryId, by, now);
        return primary;
    }

    /** Moves the vacancies merged into {@code fromId} over to {@code primaryId}, one by one. */
    public void handOver(String fromId, String primaryId, Actor by, Instant now) {
        for (Vacancy merged : vacancies.findMergedInto(fromId)) {
            VacancyChanges.change(
                    vacancies,
                    merged,
                    vacancy -> vacancy.mergedInto().filter(fromId::equals).isPresent(),
                    vacancy -> vacancy.mergeInto(primaryId, by, now));
        }
    }

    private Vacancy read(String id) {
        return vacancies.findById(id).orElseThrow(() -> new UnknownVacancyException(id));
    }
}
