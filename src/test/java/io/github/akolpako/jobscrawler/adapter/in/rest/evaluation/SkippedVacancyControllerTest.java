package io.github.akolpako.jobscrawler.adapter.in.rest.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ProblemAssert;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestSliceTest;
import io.github.akolpako.jobscrawler.application.evaluation.BuiltInRefusal;
import io.github.akolpako.jobscrawler.application.port.in.company.QueryCompaniesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.RunBuiltInEvaluationUseCase;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.SkippedVacancy;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@RestSliceTest
class SkippedVacancyControllerTest {

    private static final Instant REFUSED_AT = Instant.parse("2026-12-05T10:00:00Z");

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private RunBuiltInEvaluationUseCase builtIn;

    @Autowired
    private QueryCompaniesUseCase companies;

    @Test
    void list_skipped_answersWithReasonStageAndRun() {
        given(builtIn.skippedVacancies())
                .willReturn(List.of(
                        new SkippedVacancy(
                                "v1",
                                "Senior Java Engineer",
                                null,
                                "Example Systems AG",
                                RunStage.RATING,
                                "Vacancy v1: the answer gave nothing for it",
                                "r2",
                                REFUSED_AT),
                        new SkippedVacancy(
                                "v2",
                                "Platform Engineer",
                                null,
                                null,
                                RunStage.FILTER,
                                "Vacancy v2: bad role",
                                "r1",
                                REFUSED_AT.minusSeconds(3600))));

        assertThat(mvc.get().uri("/api/evaluation/skipped"))
                .hasStatusOk()
                .bodyJson()
                .isStrictlyEqualTo("""
                        [{"vacancyId": "v1", "title": "Senior Java Engineer", "company": "Example Systems AG",
                          "stage": "rating", "reason": "Vacancy v1: the answer gave nothing for it", "runId": "r2",
                          "refusedAt": "2026-12-05T10:00:00Z"},
                         {"vacancyId": "v2", "title": "Platform Engineer", "company": null,
                          "stage": "filter", "reason": "Vacancy v2: bad role", "runId": "r1",
                          "refusedAt": "2026-12-05T09:00:00Z"}]""");
    }

    @Test
    void list_skippedAtRenamedCompany_namesTheCompanyRecord() {
        given(builtIn.skippedVacancies())
                .willReturn(List.of(new SkippedVacancy(
                        "v1",
                        "Senior Java Engineer",
                        "company-1",
                        "Example Systems AG",
                        RunStage.RATING,
                        "Vacancy v1: the answer gave nothing for it",
                        "r2",
                        REFUSED_AT)));
        given(companies.namesOf(Set.of("company-1"))).willReturn(Map.of("company-1", "Gelbe Post AG"));

        assertThat(mvc.get().uri("/api/evaluation/skipped"))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("""
                [{"vacancyId": "v1", "company": "Gelbe Post AG"}]""");
    }

    @Test
    void list_none_answersEmpty() {
        given(builtIn.skippedVacancies()).willReturn(List.of());

        assertThat(mvc.get().uri("/api/evaluation/skipped"))
                .hasStatusOk()
                .bodyJson()
                .isStrictlyEqualTo("[]");
    }

    @Test
    void reset_free_answersNoContent() {
        assertThat(mvc.post().uri("/api/evaluation/skipped/reset")).hasStatus(HttpStatus.NO_CONTENT);

        verify(builtIn).resetSkipped();
    }

    @Test
    void reset_runGoes_answersConflict() {
        willThrow(new IllegalTransitionException(BuiltInRefusal.RESET_WHILE_RUNNING.with()))
                .given(builtIn)
                .resetSkipped();

        ProblemAssert.assertThat(mvc.post().uri("/api/evaluation/skipped/reset").exchange())
                .isProblem(
                        HttpStatus.CONFLICT,
                        "An evaluation by the model is running: reset its skipped vacancies after it ends");
    }

    @Test
    void resetOne_skipped_answersNoContent() {
        assertThat(mvc.post().uri("/api/evaluation/skipped/v1/reset")).hasStatus(HttpStatus.NO_CONTENT);

        verify(builtIn).resetSkipped("v1");
    }

    @Test
    void resetOne_unknownVacancy_answersNotFound() {
        willThrow(new UnknownVacancyException("v9")).given(builtIn).resetSkipped("v9");

        ProblemAssert.assertThat(
                        mvc.post().uri("/api/evaluation/skipped/v9/reset").exchange())
                .isProblem(HttpStatus.NOT_FOUND, "No vacancy v9");
    }

    @Test
    void resetOne_notSkipped_answersConflict() {
        willThrow(new IllegalTransitionException(BuiltInRefusal.NOT_SKIPPED.with("v1")))
                .given(builtIn)
                .resetSkipped("v1");

        ProblemAssert.assertThat(
                        mvc.post().uri("/api/evaluation/skipped/v1/reset").exchange())
                .isProblem(HttpStatus.CONFLICT, "The evaluation by the model does not skip vacancy v1");
    }
}
