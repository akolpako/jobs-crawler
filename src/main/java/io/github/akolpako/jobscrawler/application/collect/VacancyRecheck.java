package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.duplicate.DuplicateCheck;
import io.github.akolpako.jobscrawler.application.duplicate.DuplicateOutcome;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.application.shared.OptimisticRetry;
import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateChoice;
import io.github.akolpako.jobscrawler.domain.duplicate.PairVerdict;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Judges one vacancy of the review as if its text had just come on the site of its first posting, and stores the
 * decision in the same write as a collection does; the journal entry follows the write. A vacancy linked to a
 * possible duplicate keeps its link.
 */
public final class VacancyRecheck {

    private final VacancyRepository vacancies;
    private final DuplicateOutcome outcome;

    public VacancyRecheck(VacancyRepository vacancies) {
        this.vacancies = vacancies;
        this.outcome = new DuplicateOutcome(vacancies);
    }

    /** The vacancies of the review, the earliest found first, so a pass takes them in the same order every time. */
    List<Vacancy> review() {
        return vacancies.findByStatus(VacancyStatus.NEW).stream()
                .sorted(Comparator.comparing(Vacancy::discoveredAt)
                        .thenComparing(vacancy -> Objects.requireNonNull(vacancy.id(), "stored vacancy has no id")))
                .toList();
    }

    /** The site whose rules of the same site apply to the vacancy: that of its first posting. */
    static String siteOf(Vacancy vacancy) {
        return vacancy.sources().getFirst().source();
    }

    Result recheck(String id, DuplicateCheck check, Instant searchedFrom, String passId, Instant now) {
        Result result;
        try {
            result = decide(id, check, searchedFrom, now);
        } catch (RuntimeException e) {
            return new Result.Failed("vacancy " + id + ": " + reason(e));
        }
        if (!(result instanceof Result.Decided(PairVerdict verdict, DuplicateChoice choice))) {
            return result;
        }
        try {
            check.record(now, id, passId, choice);
        } catch (RuntimeException e) {
            return new Result.Failed("duplicate journal " + id + ": " + reason(e) + " (" + verdict.name() + " kept)");
        }
        return result;
    }

    private Result decide(String id, DuplicateCheck check, Instant searchedFrom, Instant now) {
        return OptimisticRetry.call(() -> {
            Optional<Vacancy> read = vacancies.findById(id);
            if (read.isEmpty()
                    || read.get().status() != VacancyStatus.NEW
                    || read.get().duplicateOf() != null) {
                return new Result.Skipped();
            }
            Vacancy current = read.get();
            Optional<DuplicateChoice> choice = check.judge(current, siteOf(current), searchedFrom);
            if (choice.isEmpty()) {
                return new Result.Alone();
            }
            outcome.apply(current, choice.get(), now);
            return new Result.Decided(choice.get().decision().verdict(), choice.get());
        });
    }

    private static String reason(RuntimeException e) {
        String message = e.getMessage();
        return message == null || message.isBlank() ? e.toString() : message;
    }

    /** What the pass did with one vacancy. */
    sealed interface Result {

        record Skipped() implements Result {}

        record Alone() implements Result {}

        record Decided(PairVerdict verdict, DuplicateChoice choice) implements Result {}

        record Failed(String error) implements Result {}
    }
}
