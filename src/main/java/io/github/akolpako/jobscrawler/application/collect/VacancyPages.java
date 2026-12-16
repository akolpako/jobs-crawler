package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.duplicate.VacancyGroups;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceBlockedException;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceException;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceThrottledException;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceUnavailableException;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.application.shared.OptimisticRetry;
import io.github.akolpako.jobscrawler.domain.run.RunMark;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyGroup;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * Asks the site about stored vacancies of the source, one vacancy page per request. A step asks at most
 * {@code limits.textsPerRun} of them and marks the run {@code limit} when more wait. A block stops the run; when the
 * source is unavailable the rest wait for the next run; any other error of one vacancy is an error of the run and
 * the step goes on.
 */
final class VacancyPages {

    private final SourceRun run;
    private final VacancyRepository vacancies;
    private final VacancyGroups groups;

    VacancyPages(SourceRun run, VacancyRepository vacancies) {
        this.run = run;
        this.vacancies = vacancies;
        this.groups = new VacancyGroups(vacancies);
    }

    /** The vacancies in {@code statuses}, in that order, that this source knows. */
    List<SourceVacancy> waiting(List<VacancyStatus> statuses) {
        return postings(statuses.stream()
                .flatMap(status -> vacancies.findByStatus(status).stream())
                .toList());
    }

    /** The postings of {@code found} on this source, in that order. */
    List<SourceVacancy> postings(List<Vacancy> found) {
        return found.stream()
                .flatMap(vacancy -> vacancy.sources().stream()
                        .filter(ref -> ref.source().equals(run.sourceId()))
                        .limit(1)
                        .map(ref -> new SourceVacancy(vacancy, ref)))
                .toList();
    }

    <T> void askEach(
            List<SourceVacancy> queue,
            Function<SourceVacancy, SiteRequest<T>> request,
            BiConsumer<SourceVacancy, T> answer) {
        int limit = run.config().limits().textsPerRun();
        for (int i = 0; i < queue.size(); i++) {
            if (i == limit) {
                run.progress().mark(RunMark.LIMIT);
                return;
            }
            SourceVacancy pending = queue.get(i);
            T value;
            try {
                value = run.caller().call(request.apply(pending));
            } catch (SourceBlockedException | SourceThrottledException e) {
                throw e;
            } catch (SourceUnavailableException e) {
                run.progress().addError(e);
                return;
            } catch (SourceException e) {
                run.progress().addError(e);
                continue;
            }
            answer.accept(pending, value);
        }
    }

    /**
     * Records that the source took its posting down, unless the vacancy left the status it was queued in meanwhile,
     * for example because the user decided on it, or the primary of its group is no longer in one of
     * {@code primaryStatuses}. The primary closes when no posting of its group is left, see {@link VacancyGroup}.
     */
    void takeDown(SourceVacancy pending, Set<VacancyStatus> primaryStatuses) {
        String id = Objects.requireNonNull(pending.vacancy().id(), "stored vacancy has no id");
        VacancyStatus queued = pending.vacancy().status();
        try {
            boolean closed = OptimisticRetry.call(() -> {
                Vacancy current = vacancies.findById(id).orElse(null);
                if (current == null || current.status() != queued) {
                    return false;
                }
                VacancyGroup group = groups.of(current);
                if (!primaryStatuses.contains(group.primary().status())) {
                    return false;
                }
                List<Vacancy> changed =
                        group.takenDown(id, run.sourceId(), run.clock().instant());
                changed.forEach(vacancies::update);
                return group.primary().status() == VacancyStatus.CLOSED;
            });
            if (closed) {
                run.progress().closed();
            }
        } catch (ConcurrentUpdateException | UnknownVacancyException e) {
            run.progress().addError(run.sourceId() + " close " + pending.externalId() + ": " + e.getMessage());
        }
    }
}
