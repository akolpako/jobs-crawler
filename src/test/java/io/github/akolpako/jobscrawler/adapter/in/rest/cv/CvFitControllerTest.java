package io.github.akolpako.jobscrawler.adapter.in.rest.cv;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ProblemAssert;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestSliceTest;
import io.github.akolpako.jobscrawler.application.port.in.cv.AdviceAvailability;
import io.github.akolpako.jobscrawler.application.port.in.cv.AdviceProgress;
import io.github.akolpako.jobscrawler.application.port.in.cv.AdviseCvUseCase;
import io.github.akolpako.jobscrawler.application.port.in.cv.CheckCvUseCase;
import io.github.akolpako.jobscrawler.application.port.in.cv.CvFit;
import io.github.akolpako.jobscrawler.application.port.in.cv.CvFitView;
import io.github.akolpako.jobscrawler.application.port.in.cv.ManageCvUseCase;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.domain.cv.CvFinding;
import io.github.akolpako.jobscrawler.domain.cv.CvKeyword;
import io.github.akolpako.jobscrawler.domain.cv.CvRefusal;
import io.github.akolpako.jobscrawler.domain.cv.KeywordSource;
import io.github.akolpako.jobscrawler.domain.fixture.CvFitAdviceFixture;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.run.StopReason;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@RestSliceTest
class CvFitControllerTest {

    private static final String NO_VALUES = """
            "level": null, "chars": null, "pagesWithoutText": [], "unmapped": null, "email": null, "phone": null,
            "linkedin": null, "found": [], "missing": [], "formats": [], "ranges": null, "descending": null,
            "pages": null, "words": null, "fonts": [], "count": null, "columns": null, "tables": null,
            "textBoxes": null, "examples": [], "size": null""";

    private static final String ADVICE =
            "\"advice\": {\"canRun\": false, \"blockedBy\": \"key_missing\", \"provider\": \"anthropic\", \"estimateUsd\": null}";
    private static final String NO_FIT = "\"fit\": {\"state\": \"none\", \"runId\": null, \"at\": null, "
            + "\"by\": null, \"model\": null, \"provider\": null, \"costUsd\": null, \"reason\": null, \"keywords\": [], "
            + "\"recommendations\": []}, " + ADVICE;
    private static final CvFitView NONE = new CvFitView(new AdviceProgress.Idle(), null, null, null);

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private CheckCvUseCase checks;

    @Autowired
    private AdviseCvUseCase advice;

    @Autowired
    private ManageCvUseCase cvs;

    @BeforeEach
    void noCallPossible() {
        given(advice.availability(AiTask.CV_FIT, null))
                .willReturn(
                        new AdviceAvailability(AdviceAvailability.Blocker.KEY_MISSING, ProviderKind.ANTHROPIC, null));
    }

    @Test
    void get_withCv_returnsFindings() {
        given(advice.fit("vacancy-1")).willReturn(Optional.of(NONE));
        given(checks.fit("vacancy-1"))
                .willReturn(new CvFit(
                        true,
                        true,
                        List.of(
                                new CvFinding.Keywords(
                                        KeywordSource.SHAPE,
                                        List.of(new CvKeyword("AWS", null, true), new CvKeyword("K8s", null, false))),
                                new CvFinding.LanguageMatch("de", "en"),
                                new CvFinding.Headline(false, "Java Engineer"))));

        assertThat(mvc.get().uri("/api/vacancies/vacancy-1/cv-fit"))
                .hasStatusOk()
                .bodyJson()
                .isStrictlyEqualTo(
                        "{\"cv\": true, \"text\": true, " + NO_FIT + ", \"findings\": ["
                                + "{\"key\": \"keywords\", \"severity\": \"info\", " + NO_VALUES
                                + ", \"language\": null, \"vacancyLanguage\": null, \"source\": \"shape\", \"keywords\": ["
                                + "{\"term\": \"AWS\", \"importance\": null, \"found\": true},"
                                + "{\"term\": \"K8s\", \"importance\": null, \"found\": false}], \"role\": null},"
                                + "{\"key\": \"language_match\", \"severity\": \"info\", " + NO_VALUES
                                + ", \"language\": \"en\", \"vacancyLanguage\": \"de\", \"source\": null, \"keywords\": [], \"role\": null},"
                                + "{\"key\": \"headline\", \"severity\": \"info\", " + NO_VALUES
                                + ", \"language\": null, \"vacancyLanguage\": null, \"source\": null, \"keywords\": [], \"role\": \"Java Engineer\"}]}");
    }

    @Test
    void get_readsAdviceBeforeChecks() {
        given(advice.fit("vacancy-1")).willReturn(Optional.of(NONE));
        given(checks.fit("vacancy-1")).willReturn(new CvFit(true, true, List.of()));

        assertThat(mvc.get().uri("/api/vacancies/vacancy-1/cv-fit")).hasStatusOk();

        InOrder reads = inOrder(advice, checks);
        reads.verify(advice).fit("vacancy-1");
        reads.verify(checks).fit("vacancy-1");
    }

    @Test
    void get_withoutCv_returnsNoFindings() {
        given(checks.fit("vacancy-1")).willReturn(new CvFit(false, false, List.of()));

        assertThat(mvc.get().uri("/api/vacancies/vacancy-1/cv-fit"))
                .hasStatusOk()
                .bodyJson()
                .isStrictlyEqualTo("{\"cv\": false, \"text\": false, \"findings\": [], \"fit\": null, " + ADVICE + "}");
    }

    @Test
    void get_callFailed_returnsReason() {
        given(checks.fit("vacancy-1")).willReturn(new CvFit(true, true, List.of()));
        given(advice.fit("vacancy-1"))
                .willReturn(Optional.of(new CvFitView(
                        new AdviceProgress.Failed("run-7", StopReason.INTERRUPTED),
                        CvFitAdviceFixture.create().build(),
                        null,
                        ProviderKind.ANTHROPIC)));

        assertThat(mvc.get().uri("/api/vacancies/vacancy-1/cv-fit"))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("""
                        {"fit": {"state": "failed", "runId": "run-7", "at": "2026-12-01T09:10:00Z", "by": "built_in",
                         "model": "claude-sonnet-5-5", "costUsd": null, "reason": "interrupted", "provider": "anthropic",
                         "keywords": [{"term": "Kotlin", "alsoAs": ["Kotlin/JVM"], "importance": "required",
                          "vacancyQuote": "Experience with Kotlin"}],
                         "recommendations": [{"kind": "emphasize", "priority": "medium",
                          "vacancyQuote": "Experience with Kotlin",
                          "cvQuote": "Senior Java Engineer at Example Systems AG",
                          "suggestion": "Put the JVM languages you used first"}]}}""");
    }

    @Test
    void post_shortlisted_returnsAcceptedWithRun() {
        given(advice.startFit("vacancy-1")).willReturn("run-8");

        assertThat(mvc.post().uri("/api/vacancies/vacancy-1/cv-fit"))
                .hasStatus(HttpStatus.ACCEPTED)
                .bodyJson()
                .isStrictlyEqualTo("{\"runId\": \"run-8\"}");
    }

    @Test
    void post_agentPrepares_returnsConflict() {
        given(advice.startFit("vacancy-1")).willThrow(new IllegalTransitionException(CvRefusal.BY_AGENT.with()));

        ProblemAssert.assertThat(mvc.post().uri("/api/vacancies/vacancy-1/cv-fit"))
                .isProblem(
                        HttpStatus.CONFLICT,
                        "The preparation is set to the agent: run /jobs prepare in Claude Code, or switch it to the API "
                                + "in Settings → AI");
    }

    @Test
    void post_notInPrepare_returnsConflict() {
        given(advice.startFit("vacancy-1"))
                .willThrow(new IllegalTransitionException(CvRefusal.FIT_STATUS.with("applied")));

        ProblemAssert.assertThat(mvc.post().uri("/api/vacancies/vacancy-1/cv-fit"))
                .isProblem(
                        HttpStatus.CONFLICT,
                        "Recommendations for a vacancy are written only in Prepare; status: applied");
    }

    @Test
    void post_unknownVacancy_returnsNotFound() {
        given(advice.startFit("vacancy-9")).willThrow(new UnknownVacancyException("vacancy-9"));

        ProblemAssert.assertThat(mvc.post().uri("/api/vacancies/vacancy-9/cv-fit"))
                .isProblem(HttpStatus.NOT_FOUND, "No vacancy vacancy-9");
    }

    @Test
    void get_unknownVacancy_returnsNotFound() {
        given(checks.fit("vacancy-9")).willThrow(new UnknownVacancyException("vacancy-9"));

        ProblemAssert.assertThat(mvc.get().uri("/api/vacancies/vacancy-9/cv-fit"))
                .isProblem(HttpStatus.NOT_FOUND, "No vacancy vacancy-9");
    }
}
