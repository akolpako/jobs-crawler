package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.duplicate.DuplicateCheck;
import io.github.akolpako.jobscrawler.application.duplicate.DuplicateOutcome;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.application.port.out.collect.PostingText;
import io.github.akolpako.jobscrawler.application.port.out.collect.VacancyNotFoundException;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.application.shared.OptimisticRetry;
import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateChoice;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Downloads the texts of the source's {@code discovered} vacancies, freshest first. A vacancy the site no longer has
 * is closed. Facts that come with a text fill the vacancy's empty facts in the same write; the employer's logo the
 * text shows goes to its posting right after. A text is stored only
 * while its vacancy is still {@code discovered}: the user may have blocked its company during the download. Before
 * the vacancy goes on, the {@link DuplicateCheck} links it to an earlier one or merges it into that one, in the same
 * write as the text. A check that fails leaves the vacancy without a link; a journal entry that fails to be written
 * leaves the decision as it is: the journal explains decisions, it does not make them. Both go to the run's errors.
 *
 * <p>A bare "not found", without a page that says so, may be a refusal rather than a posting taken down: the third
 * such answer in a row closes nothing and ends the texts of this run. Any other answer to a text breaks the row.
 * One per run.
 */
final class TextFetch {

    static final int BARE_NOT_FOUND_IN_A_ROW = 3;
    static final String BARE_NOT_FOUND_ERROR = "three postings in a row answered 404";

    private final SourceRun run;
    private final VacancyPages pages;
    private final VacancyRepository vacancies;
    private final DuplicateCheck duplicates;
    private final DuplicateOutcome outcome;
    private int bareNotFound;

    TextFetch(SourceRun run, VacancyPages pages, VacancyRepository vacancies, DuplicateCheck duplicates) {
        this.run = run;
        this.pages = pages;
        this.vacancies = vacancies;
        this.duplicates = duplicates;
        this.outcome = new DuplicateOutcome(vacancies);
    }

    void run() {
        List<SourceVacancy> queue = pages.waiting(List.of(VacancyStatus.DISCOVERED)).stream()
                .sorted(Comparator.comparing(SourceVacancy::postedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
        try {
            pages.askEach(
                    queue,
                    pending -> SiteRequest.posting(
                            pending.externalId(), () -> download(pending), Answer.Gone.class::isInstance),
                    this::take);
        } catch (BareNotFoundInARow e) {
            run.progress().addError(BARE_NOT_FOUND_ERROR);
        }
    }

    private Answer download(SourceVacancy pending) {
        try {
            Answer.Text text = new Answer.Text(run.source().fetchText(pending.externalId()));
            bareNotFound = 0;
            return text;
        } catch (VacancyNotFoundException e) {
            bareNotFound = e.bare() ? bareNotFound + 1 : 0;
            return new Answer.Gone();
        } catch (RuntimeException e) {
            bareNotFound = 0;
            throw e;
        }
    }

    private void take(SourceVacancy pending, Answer answer) {
        switch (answer) {
            case Answer.Gone gone when bareNotFound == BARE_NOT_FOUND_IN_A_ROW -> throw new BareNotFoundInARow();
            case Answer.Gone gone -> {
                pages.takeDown(pending, Set.of(VacancyStatus.DISCOVERED));
                run.progress().progress();
            }
            case Answer.Text(PostingText posting)
            when posting.text().isBlank() ->
                run.progress().addError(run.sourceId() + " text " + pending.externalId() + ": empty text");
            case Answer.Text(PostingText posting) -> {
                store(pending, posting);
                run.progress().progress();
            }
        }
    }

    private void store(SourceVacancy pending, PostingText posting) {
        Optional<Judged> judged;
        try {
            judged = attach(pending.vacancy(), posting);
        } catch (ConcurrentUpdateException | UnknownVacancyException e) {
            // A conflict on the vacancy, not on the run, or the duplicate is gone: the text waits for the next run.
            run.progress().addError(run.sourceId() + " text " + pending.externalId() + ": " + e.getMessage());
            return;
        }
        if (judged.isEmpty()) {
            return;
        }
        run.progress().fetched();
        String logo = posting.logoUrl();
        if (logo != null) {
            vacancies.addLogoLinks(run.sourceId(), Map.of(pending.externalId(), logo));
        }
        switch (judged.get()) {
            case Judged.Chosen(String id, DuplicateChoice choice) -> {
                if (choice.decision().verdict().merges()) {
                    run.progress().merged();
                }
                record(pending, id, choice);
            }
            case Judged.Failed(RuntimeException error) ->
                run.progress().addError(run.sourceId() + " duplicates " + pending.externalId() + ": " + reason(error));
            case Judged.Alone alone -> {
                // No earlier vacancy of the company to compare with.
            }
        }
    }

    /** @return empty when the text was not stored: the vacancy is gone or no longer waits for it */
    private Optional<Judged> attach(Vacancy queued, PostingText posting) {
        String id = Objects.requireNonNull(queued.id(), "stored vacancy has no id");
        return OptimisticRetry.call(() -> {
            Vacancy current = vacancies.findById(id).orElse(null);
            if (current == null || current.status() != VacancyStatus.DISCOVERED) {
                return Optional.empty();
            }
            Instant now = run.clock().instant();
            current.attachText(posting.text(), posting.attrs(), now);
            Judged judged = judge(id, current);
            if (judged instanceof Judged.Chosen chosen) {
                outcome.apply(current, chosen.choice(), now);
            } else {
                vacancies.update(current);
            }
            return Optional.of(judged);
        });
    }

    private Judged judge(String id, Vacancy fetched) {
        try {
            return duplicates
                    .judge(fetched, run.sourceId(), run.progress().startedAt())
                    .<Judged>map(choice -> new Judged.Chosen(id, choice))
                    .orElseGet(Judged.Alone::new);
        } catch (RuntimeException e) {
            return new Judged.Failed(e);
        }
    }

    private void record(SourceVacancy pending, String id, DuplicateChoice choice) {
        try {
            duplicates.record(run.clock().instant(), id, run.progress().runId(), choice);
        } catch (RuntimeException e) {
            run.progress().addError(run.sourceId() + " duplicate journal " + pending.externalId() + ": " + reason(e));
        }
    }

    private static String reason(RuntimeException e) {
        String message = e.getMessage();
        return message == null || message.isBlank() ? e.toString() : message;
    }

    /** What the check for duplicates said about a stored text. */
    private sealed interface Judged {

        record Chosen(String vacancyId, DuplicateChoice choice) implements Judged {}

        record Alone() implements Judged {}

        record Failed(RuntimeException error) implements Judged {}
    }

    /** Ends the texts of the run, see the class comment. */
    private static final class BareNotFoundInARow extends RuntimeException {

        BareNotFoundInARow() {
            super(BARE_NOT_FOUND_ERROR, null, false, false);
        }
    }

    private sealed interface Answer {

        record Text(PostingText posting) implements Answer {}

        record Gone() implements Answer {}
    }
}
