package io.github.akolpako.jobscrawler.adapter.in.rest.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ProblemAssert;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestSliceTest;
import io.github.akolpako.jobscrawler.application.port.in.model.ConfigurePlanUseCase;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.domain.fixture.AiSettingsFixture;
import io.github.akolpako.jobscrawler.domain.model.AiSettings;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.AiTaskName;
import io.github.akolpako.jobscrawler.domain.model.ModelRefusal;
import io.github.akolpako.jobscrawler.domain.model.StageWorker;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@RestSliceTest
class ModelPlanControllerTest {

    private static final String PLAN_JSON = """
            {"tasks": [
              {"task": "card_check", "choice": "preset", "tier": "economy", "provider": null, "model": null, "effort": null},
              {"task": "hard_rules", "choice": "fixed", "tier": null, "provider": "anthropic", "model": "claude-haiku-5-5", "effort": "low"},
              {"task": "rejection_check", "choice": "fixed", "tier": null, "provider": "anthropic", "model": "claude-haiku-5-5", "effort": "high"},
              {"task": "company_briefs", "choice": "fixed", "tier": null, "provider": "anthropic", "model": "claude-sonnet-5-5", "effort": "low"},
              {"task": "rating", "choice": "preset", "tier": "balanced", "provider": null, "model": null, "effort": null},
              {"task": "translation", "choice": "fixed", "tier": null, "provider": "anthropic", "model": "claude-haiku-4-5-20251001", "effort": null},
              {"task": "cv_review", "choice": "fixed", "tier": null, "provider": "anthropic", "model": "claude-opus-5-5", "effort": "xhigh"},
              {"task": "cv_fit", "choice": "preset", "tier": "quality", "provider": null, "model": null, "effort": null}],
             "evaluate": "agent", "prepare": "api", "limits": {"vacanciesPerStage": 50, "costUsd": 0.75},
             "version": 3}""";
    private static final AiSettings PLAN = AiSettingsFixture.differentPerTask()
            .withWorkers(StageWorker.AGENT, StageWorker.API)
            .withVersion(3L)
            .build();
    private static final String INCOMPLETE =
            ": the choice is incomplete: preset takes a tier, fixed takes provider and model, unset is only for a task that cannot be off";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private ConfigurePlanUseCase configure;

    @Test
    void get_nothingSaved_returnsRequiredTasksUnsetAndTheOthersOff() {
        given(configure.plan()).willReturn(AiSettings.EMPTY);

        assertThat(mvc.get().uri("/api/model/plan")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"tasks": [
                   {"task": "card_check", "choice": "off"}, {"task": "hard_rules", "choice": "unset"},
                   {"task": "rejection_check", "choice": "off"}, {"task": "company_briefs", "choice": "off"},
                   {"task": "rating", "choice": "unset"}, {"task": "translation", "choice": "off"},
                   {"task": "cv_review", "choice": "off"}, {"task": "cv_fit", "choice": "off"}],
                 "version": null}""");
    }

    @Test
    void put_anotherChoiceForEachTask_savesAndReturnsIt() {
        given(configure.savePlan(PLAN)).willReturn(PLAN.withVersion(4L));

        assertThat(put(PLAN_JSON))
                .hasStatusOk()
                .bodyJson()
                .isStrictlyEqualTo(PLAN_JSON.replace("\"version\": 3", "\"version\": 4"));
    }

    @Test
    void put_staleVersion_returnsConflict() {
        given(configure.savePlan(PLAN))
                .willThrow(new ConcurrentUpdateException(StoreRefusal.MODEL_SETTINGS_CHANGED.with()));

        ProblemAssert.assertThat(put(PLAN_JSON))
                .isProblem(HttpStatus.CONFLICT, "AI settings changed since they were read, or are gone");
    }

    @Test
    void put_refusedByTheUseCase_namesTheTask() {
        given(configure.savePlan(any()))
                .willThrow(new InvalidValueException(
                        ModelRefusal.PROVIDER_MISSING.with(AiTaskName.of(AiTask.RATING), "Anthropic")));

        ProblemAssert.assertThat(put(PLAN_JSON))
                .isProblem(
                        HttpStatus.BAD_REQUEST,
                        "Evaluation: rating: provider Anthropic is not set up: save its key first");
    }

    @Test
    void put_requiredTaskOff_returnsBadRequest() {
        ProblemAssert.assertThat(put(withRating("\"choice\": \"off\"")))
                .isProblem(HttpStatus.BAD_REQUEST, "Evaluation: rating: this task cannot be switched off");
    }

    @Test
    void put_requiredTaskOff_answersTheKeyOfTheTask() {
        MvcTestResult result = put(withRating("\"choice\": \"off\""));

        assertThat(result).bodyJson().extractingPath("$.task").isEqualTo("rating");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            "choice": "preset"
            "choice": "fixed"
            "choice": "fixed", "provider": "anthropic"
            "choice": "fixed", "model": "claude-opus-5-5"
            "choice": "preset", "tier": "economy", "provider": "anthropic"
            """)
    void put_incompleteChoice_namesTheTask(String choice) {
        ProblemAssert.assertThat(put(withRating(choice)))
                .isProblem(HttpStatus.BAD_REQUEST, "Evaluation: rating" + INCOMPLETE);
    }

    @Test
    void put_taskMissing_namesIt() {
        String withoutRating = PLAN_JSON.replaceAll("\\{\"task\": \"rating\"[^}]*},", "");

        ProblemAssert.assertThat(put(withoutRating))
                .isProblem(HttpStatus.BAD_REQUEST, "Evaluation: rating" + INCOMPLETE);
    }

    @Test
    void put_taskTwice_namesIt() {
        String ratingTwice = PLAN_JSON.replace("\"task\": \"translation\"", "\"task\": \"rating\"");

        ProblemAssert.assertThat(put(ratingTwice)).isProblem(HttpStatus.BAD_REQUEST, "Evaluation: rating" + INCOMPLETE);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            "tasks"    | tasks is required
            "evaluate" | evaluate is required
            "prepare"  | prepare is required
            "limits"   | limits is required
            """)
    void put_withoutField_returnsBadRequest(String field, String detail) {
        ProblemAssert.assertThat(put(PLAN_JSON.replace(field, "\"other\""))).isProblem(HttpStatus.BAD_REQUEST, detail);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            "choice": "preset", "tier": "cheap" | Unknown tasks.tier 'cheap'
            "choice": "always"                  | Unknown tasks.choice 'always'
            "tier": "balanced"                  | tasks.choice is required
            """)
    void put_badKeys_returnsBadRequest(String choice, String detail) {
        ProblemAssert.assertThat(put(withRating(choice))).isProblem(HttpStatus.BAD_REQUEST, detail);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            {"vacanciesPerStage": 0, "costUsd": 2}     | limits.vacanciesPerStage must be from 1 to 1000
            {"vacanciesPerStage": 10, "costUsd": 1001} | limits.costUsd must be from 0 to 1000.00 dollars, at most in cents
            {"vacanciesPerStage": 10}                  | limits.costUsd is required
            """)
    void put_badLimits_returnsBadRequest(String limits, String detail) {
        ProblemAssert.assertThat(put(PLAN_JSON.replace("{\"vacanciesPerStage\": 50, \"costUsd\": 0.75}", limits)))
                .isProblem(HttpStatus.BAD_REQUEST, detail);
    }

    private static String withRating(String choice) {
        return PLAN_JSON.replace(
                "\"task\": \"rating\", \"choice\": \"preset\", \"tier\": \"balanced\", \"provider\": null, \"model\": null, \"effort\": null",
                "\"task\": \"rating\", " + choice);
    }

    private MvcTestResult put(String body) {
        return mvc.put()
                .uri("/api/model/plan")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .exchange();
    }
}
