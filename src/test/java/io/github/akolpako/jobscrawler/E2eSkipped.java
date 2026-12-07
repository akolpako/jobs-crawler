package io.github.akolpako.jobscrawler;

import io.github.akolpako.jobscrawler.application.port.out.evaluation.CriteriaRepository;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.domain.fixture.RunFixture;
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

/**
 * Two vacancies of {@link E2eFilterBatch} the built-in evaluation skips: a finished built-in run two days ago gave up
 * on them for the filter with the active criteria, so Evaluate lists them under Skipped until a reset. Stored on
 * request only. The run starts two days before now: the server counts the days a refusal holds from the clock, and
 * the Digest names an ended run only on the day it ended, so after a reset the Evaluate tile has no line at all.
 */
final class E2eSkipped {

    static final String FIRST_REASON = "The model gave no verdict for the hard rule level after two corrections";
    static final String SECOND_REASON = "The model quoted a line the text does not have";

    private final E2eFilterBatch batch;
    private final VacancyRepository vacancies;
    private final CriteriaRepository criteria;
    private final RunRepository runs;

    E2eSkipped(E2eFilterBatch batch, VacancyRepository vacancies, CriteriaRepository criteria, RunRepository runs) {
        this.batch = batch;
        this.vacancies = vacancies;
        this.criteria = criteria;
        this.runs = runs;
    }

    void seed() {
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
        runs.insert(run);
    }
}
