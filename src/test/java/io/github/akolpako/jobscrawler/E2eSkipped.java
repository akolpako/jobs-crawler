package io.github.akolpako.jobscrawler;

import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationStage;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallCause;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallError;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallErrorKind;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CallOutcome;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CriteriaRepository;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.InvalidPart;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCallJournal;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelCorrection;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.PlacesOutcome;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.domain.fixture.ModelCallFixture;
import io.github.akolpako.jobscrawler.domain.fixture.RunFixture;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import io.github.akolpako.jobscrawler.domain.run.RefusedVacancy;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Two vacancies of {@link E2eFilterBatch} the built-in evaluation skips: a finished built-in run two days ago gave up
 * on them for the filter with the active criteria, so Evaluate lists them under Skipped until a reset. Stored on
 * request only. The run starts two days before now: the server counts the days a refusal holds from the clock, and
 * the Digest names an ended run only on the day it ended, so after a reset the Evaluate tile has no line at all.
 * {@link #seedWithJournal()} adds the journal of the calls that lost them: three attempts of one batch, the first
 * with a place not taken, and one call about places alone whose two places were not taken either.
 */
final class E2eSkipped {

    static final String FIRST_REASON = "The model gave no verdict for the hard rule level after two corrections";
    static final String SECOND_REASON = "The model quoted a line the text does not have";
    static final String TOO_LONG = "the quote is longer than 300 characters";
    static final String NOT_IN_TEXT = "the quote is not in the text of the vacancy";
    private static final String BATCH = "batch-e2e";
    private static final String PLACES_BATCH = "batch-e2e-places";
    /** Stands for a vacancy id the model put where a place's key belongs; fixed, as the screenshots show it. */
    private static final String FOREIGN_ID = "0123456789abcdef01234567";

    private final E2eFilterBatch batch;
    private final VacancyRepository vacancies;
    private final CriteriaRepository criteria;
    private final RunRepository runs;
    private final ModelCallJournal journal;

    E2eSkipped(
            E2eFilterBatch batch,
            VacancyRepository vacancies,
            CriteriaRepository criteria,
            RunRepository runs,
            ModelCallJournal journal) {
        this.batch = batch;
        this.vacancies = vacancies;
        this.criteria = criteria;
        this.runs = runs;
        this.journal = journal;
    }

    void seed() {
        store();
    }

    void seedWithJournal() {
        Run run = store();
        List<RefusedVacancy> refused = run.builtIn().orElseThrow().refused();
        String junior = refused.get(0).vacancyId();
        String senior = refused.get(1).vacancyId();
        List<String> both = List.of(junior, senior);
        Instant at = run.startedAt().plusSeconds(5);
        journal.record(call(run, 1, CallCause.FIRST, at)
                .withOutcome(new CallOutcome(
                        both,
                        2,
                        List.of(),
                        List.of(
                                new CallError(junior, CallErrorKind.PART_SHAPE, TOO_LONG),
                                new CallError(senior, CallErrorKind.SERVER_REFUSED, NOT_IN_TEXT)),
                        List.of(),
                        List.of(),
                        new PlacesOutcome(2, 1, List.of(notAnswered("musterlingen")))))
                .withAnswer("{\"verdicts\":[{\"id\":\"%s\",\"level\":\"strong\"}]}".formatted(junior))
                .build());
        journal.record(call(run, 2, CallCause.CORRECTION, at.plusSeconds(10))
                .withOutcome(new CallOutcome(
                        both,
                        1,
                        List.of(),
                        List.of(new CallError(senior, CallErrorKind.SERVER_REFUSED, NOT_IN_TEXT)),
                        List.of(junior),
                        List.of(),
                        PlacesOutcome.NONE))
                .withCorrection(new ModelCorrection("{}", TOO_LONG))
                .withAnswer("{\"verdicts\":[]}")
                .build());
        journal.record(call(run, 3, CallCause.CORRECTION, at.plusSeconds(20))
                .withOutcome(new CallOutcome(both, 0, List.of(), List.of(), both, List.of(), PlacesOutcome.NONE))
                .withCorrection(new ModelCorrection("{}", NOT_IN_TEXT))
                .build());
        journal.record(call(run, 1, CallCause.FIRST, at.plusSeconds(30))
                .withBatchId(PLACES_BATCH)
                .withOutcome(new CallOutcome(
                        List.of(),
                        0,
                        List.of(),
                        List.of(),
                        List.of(),
                        List.of(),
                        new PlacesOutcome(2, 0, List.of(notAnswered("beispielstadt"), notAnswered("testwil am see")))))
                .build());
    }

    private static InvalidPart notAnswered(String key) {
        return new InvalidPart(
                key,
                "Place %s: no answer under its key from places[].key; the answers under [%s] are not places of this batch"
                        .formatted(key, FOREIGN_ID));
    }

    private static ModelCallFixture call(Run run, int attempt, CallCause cause, Instant at) {
        return ModelCallFixture.create()
                .withRunId(Objects.requireNonNull(run.id(), "run.id"))
                .withStage(EvaluationStage.FILTER)
                .withBatchId(BATCH)
                .withAttempt(attempt, cause)
                .at(at)
                .withUsage(new TokenUsage(5_200, 640, 0, 0, 0), "0.0084");
    }

    private Run store() {
        batch.seed();
        int version = criteria.findActive().orElseThrow().version();
        List<Vacancy> fetched = vacancies.findByStatus(VacancyStatus.FETCHED).stream()
                .filter(vacancy -> "Gurten Software AG".equals(vacancy.company()))
                .sorted(Comparator.comparing(Vacancy::role))
                .toList();
        Instant startedAt = Instant.now().minus(Duration.ofDays(2));
        Run run = RunFixture.builtIn().startedAt(startedAt).withModelsChosen().build();
        run.refused(new RefusedVacancy(
                fetched.get(0).id(),
                RunStage.FILTER,
                version,
                FIRST_REASON,
                fetched.get(0).role(),
                null));
        run.refused(new RefusedVacancy(
                fetched.get(1).id(),
                RunStage.FILTER,
                version,
                SECOND_REASON,
                fetched.get(1).role(),
                null));
        run.end(StopReason.DONE, null, startedAt.plusSeconds(40));
        return runs.insert(run);
    }
}
