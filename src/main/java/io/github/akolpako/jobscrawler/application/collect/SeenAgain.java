package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.application.shared.OptimisticRetry;
import io.github.akolpako.jobscrawler.domain.vacancy.ClosedReason;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.time.Instant;
import java.util.Collection;
import java.util.Objects;

/**
 * Sends the vacancies closed as {@link ClosedReason#UNSEEN} that a search of the source shows again back to the
 * queue of texts. A vacancy closed for another reason stays closed.
 */
final class SeenAgain {

    private final SourceRun run;
    private final VacancyRepository vacancies;

    SeenAgain(SourceRun run, VacancyRepository vacancies) {
        this.run = run;
        this.vacancies = vacancies;
    }

    /** Reopens those of the stored vacancies with one of {@code externalIds} on this source that closed unseen. */
    void reopen(Collection<String> externalIds, Instant now) {
        vacancies.findClosedUnseen(run.sourceId(), externalIds).forEach(vacancy -> reopen(vacancy, now));
    }

    private void reopen(Vacancy closed, Instant now) {
        String id = Objects.requireNonNull(closed.id(), "stored vacancy has no id");
        try {
            OptimisticRetry.call(() -> {
                vacancies
                        .findById(id)
                        .filter(current -> current.closedReason()
                                .filter(ClosedReason.UNSEEN::equals)
                                .isPresent())
                        .ifPresent(current -> {
                            current.reopenSeen(now);
                            vacancies.update(current);
                        });
                return null;
            });
        } catch (ConcurrentUpdateException e) {
            run.progress().addError(run.sourceId() + " reopen " + id + ": " + e.getMessage());
        }
    }
}
