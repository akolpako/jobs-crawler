package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.duplicate.VacancyGroups;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.application.shared.OptimisticRetry;
import io.github.akolpako.jobscrawler.domain.vacancy.SourceRef;
import io.github.akolpako.jobscrawler.domain.vacancy.UnseenPeriod;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyGroup;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * Closes the source's {@code discovered} vacancies that no site shows any more, without a request to a site: every
 * posting of the vacancy's group that is not taken down is {@link UnseenPeriod unseen} by the complete searches of
 * its own source. The searches counted are the stored ones, so the current run's search counts from the next run on.
 * A vacancy a search shows again waits for its text again, see {@link SeenAgain}.
 */
final class UnseenExpiry {

    private final SourceRun run;
    private final VacancyRepository vacancies;
    private final RunRepository runs;
    private final VacancyGroups groups;

    UnseenExpiry(SourceRun run, VacancyRepository vacancies, RunRepository runs) {
        this.run = run;
        this.vacancies = vacancies;
        this.runs = runs;
        this.groups = new VacancyGroups(vacancies);
    }

    void run() {
        Instant now = run.clock().instant();
        Instant seenBefore = UnseenPeriod.seenBefore(now);
        vacancies.findByStatus(VacancyStatus.DISCOVERED).stream()
                .filter(vacancy -> vacancy.sources().stream()
                        .anyMatch(ref -> ref.source().equals(run.sourceId())
                                && ref.lastSeenAt().isBefore(seenBefore)))
                .forEach(vacancy -> close(vacancy, now));
    }

    private void close(Vacancy candidate, Instant now) {
        String id = Objects.requireNonNull(candidate.id(), "stored vacancy has no id");
        try {
            boolean closed = OptimisticRetry.call(() -> {
                Vacancy current = vacancies.findById(id).orElse(null);
                if (current == null || current.status() != VacancyStatus.DISCOVERED) {
                    return false;
                }
                VacancyGroup group = groups.of(current);
                if (!unseen(group)) {
                    return false;
                }
                current.closeUnseen(now);
                vacancies.update(current);
                return true;
            });
            if (closed) {
                run.progress().closed();
            }
        } catch (ConcurrentUpdateException | UnknownVacancyException e) {
            run.progress().addError(run.sourceId() + " close unseen " + id + ": " + e.getMessage());
        }
    }

    private boolean unseen(VacancyGroup group) {
        List<SourceRef> listed = group.postings().filter(ref -> !ref.gone()).toList();
        return !listed.isEmpty() && listed.stream().allMatch(this::unseen);
    }

    private boolean unseen(SourceRef posting) {
        return UnseenPeriod.unseen(
                posting.lastSeenAt(), runs.findSearchedSince(posting.source(), posting.lastSeenAt()));
    }
}
