package io.github.akolpako.jobscrawler.application.duplicate;

import io.github.akolpako.jobscrawler.application.port.in.duplicate.MergeDuplicatesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.application.port.out.duplicate.DuplicateDecisionRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.application.shared.OptimisticRetry;
import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateDecision;
import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateRefusal;
import io.github.akolpako.jobscrawler.domain.duplicate.UserVerdict;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.vacancy.DuplicateLink;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.time.Clock;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Merges a pair the user calls one vacancy, unlinks a pair the user calls two and splits a merged vacancy off, and
 * writes each call to the journal of duplicates. A change that lost to a concurrent write of the vacancy reads it
 * again and starts over; see {@link VacancyMerge} for what a merge cut short leaves. A journal entry that fails to be
 * written is logged and leaves the change as it is: the journal explains decisions, it does not make them.
 */
public class DuplicateService implements MergeDuplicatesUseCase {

    private static final Logger log = LoggerFactory.getLogger(DuplicateService.class);

    private final VacancyRepository vacancies;
    private final DuplicateDecisionRepository decisions;
    private final VacancyMerge merge;
    private final Clock clock;

    public DuplicateService(VacancyRepository vacancies, DuplicateDecisionRepository decisions, Clock clock) {
        this.vacancies = vacancies;
        this.decisions = decisions;
        this.merge = new VacancyMerge(vacancies);
        this.clock = clock;
    }

    @Override
    public Vacancy merge(String vacancyId, @Nullable String intoId, Actor by) {
        Vacancy primary = OptimisticRetry.call(() -> {
            Vacancy duplicate = read(vacancyId);
            return merge.merge(duplicate, intoId != null ? intoId : linkedTo(duplicate), by, clock.instant());
        });
        record(vacancyId, Objects.requireNonNull(primary.id(), "stored vacancy has no id"), by, UserVerdict.MERGED);
        return primary;
    }

    @Override
    public Vacancy notDuplicate(String vacancyId, Actor by) {
        Unlinked unlinked = OptimisticRetry.call(() -> {
            Vacancy vacancy = read(vacancyId);
            DuplicateLink link = vacancy.duplicateOf();
            vacancy.notDuplicate();
            return new Unlinked(
                    vacancies.update(vacancy),
                    Objects.requireNonNull(link, "a vacancy unlinked had a link")
                            .vacancyId());
        });
        record(vacancyId, unlinked.otherId(), by, UserVerdict.NOT_DUPLICATE);
        return unlinked.vacancy();
    }

    @Override
    public Vacancy split(String vacancyId, Actor by) {
        Unlinked split = OptimisticRetry.call(() -> {
            Vacancy vacancy = read(vacancyId);
            Optional<String> primaryId = vacancy.mergedInto();
            vacancy.split(by, clock.instant());
            return new Unlinked(vacancies.update(vacancy), primaryId.orElseThrow());
        });
        record(vacancyId, split.otherId(), by, UserVerdict.SPLIT);
        return split.vacancy();
    }

    private void record(String vacancyId, String otherId, Actor by, UserVerdict verdict) {
        try {
            decisions.insert(DuplicateDecision.byUser(clock.instant(), vacancyId, otherId, by, verdict));
        } catch (RuntimeException e) {
            log.error("The journal of duplicates did not take {} of vacancy {} and {}", verdict, vacancyId, otherId, e);
        }
    }

    private static String linkedTo(Vacancy vacancy) {
        DuplicateLink link = vacancy.duplicateOf();
        if (link == null) {
            throw new InvalidValueException(DuplicateRefusal.NOT_LINKED.with(String.valueOf(vacancy.id())));
        }
        return link.vacancyId();
    }

    private Vacancy read(String id) {
        return vacancies.findById(id).orElseThrow(() -> new UnknownVacancyException(id));
    }

    /** The vacancy as stored after a change, and the other vacancy of the pair it no longer belongs to. */
    private record Unlinked(Vacancy vacancy, String otherId) {}
}
