package io.github.akolpako.jobscrawler.adapter.in.rest.model;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.EmbeddedMongoConfiguration;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpCalls;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ProblemAssert;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderAccessRepository;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@SpringBootTest
@AutoConfigureMockMvc
@Import(EmbeddedMongoConfiguration.class)
class ModelPlanIntegrationTest {

    private static final String PLAN = "/api/model/plan";
    private static final String SETTINGS = "/api/model/settings";
    private static final String PROVIDER = "/api/model/providers/anthropic";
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
             "version": null}""";
    private static final String SAVED_JSON = PLAN_JSON.replace("\"version\": null", "\"version\": 0");

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private ProviderAccessRepository keys;

    @BeforeEach
    void keyIsSaved() {
        keys.save(ModelKeyFixture.create().build());
    }

    @Test
    void put_anotherChoiceForEachTask_isReadBack() {
        put(PLAN, PLAN_JSON);

        assertThat(mvc.get().uri(PLAN)).hasStatusOk().bodyJson().isStrictlyEqualTo(SAVED_JSON);
    }

    @Test
    void put_versionReadBeforeAnotherSave_returnsConflict() {
        put(PLAN, PLAN_JSON);
        put(PLAN, SAVED_JSON);

        ProblemAssert.assertThat(put(PLAN, SAVED_JSON))
                .isProblem(HttpStatus.CONFLICT, "AI settings changed since they were read, or are gone");
    }

    @Test
    void put_firstSaveAfterAnother_returnsConflict() {
        put(PLAN, PLAN_JSON);

        ProblemAssert.assertThat(put(PLAN, PLAN_JSON))
                .isProblem(
                        HttpStatus.CONFLICT,
                        "The AI settings were saved first elsewhere, for example in another tab: yours are not saved");
    }

    @Test
    void getSettings_anotherChoiceForEachTask_showsTheModelsOfHardRulesAndRating() {
        put(PLAN, PLAN_JSON);

        assertThat(mvc.get().uri(SETTINGS)).hasStatusOk().bodyJson().isStrictlyEqualTo("""
                {"provider": "anthropic", "mode": "manual", "tier": null, "smallModel": "claude-haiku-5-5",
                 "largeModel": "claude-sonnet-5-5", "briefs": true, "translate": true, "cvAdvice": true,
                 "limits": {"vacanciesPerStage": 50, "costUsd": 0.75}, "version": 0}""");
    }

    @Test
    void putSettings_anotherLimitOverChoicePerTask_keepsEveryChoice() {
        put(PLAN, PLAN_JSON);

        put(SETTINGS, """
                {"provider": "anthropic", "mode": "manual", "smallModel": "claude-haiku-5-5",
                 "largeModel": "claude-sonnet-5-5", "briefs": true, "translate": true, "cvAdvice": true,
                 "limits": {"vacanciesPerStage": 60, "costUsd": 0.75}, "version": 0}""");

        assertThat(mvc.get().uri(PLAN))
                .hasStatusOk()
                .bodyJson()
                .isStrictlyEqualTo(SAVED_JSON
                        .replace("\"vacanciesPerStage\": 50", "\"vacanciesPerStage\": 60")
                        .replace("\"version\": 0", "\"version\": 1"));
    }

    @Test
    void getOptions_keyWithoutCheck_givesTasksModelsEffortsAndPresets() {
        assertThat(mvc.get().uri("/api/model/options")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"tasks": [
                   {"task": "card_check", "stage": "collect", "mayBeOff": true, "needsWebSearch": false,
                    "costPer": "source_run", "stopsAtUsd": 0.05},
                   {"task": "hard_rules", "stage": "evaluate", "mayBeOff": false, "needsWebSearch": false,
                    "costPer": "typical_run", "stopsAtUsd": null},
                   {"task": "rejection_check", "mayBeOff": true, "costPer": null}, {"task": "company_briefs", "needsWebSearch": true},
                   {"task": "rating", "mayBeOff": false}, {"task": "translation", "mayBeOff": true},
                   {"task": "cv_review", "stage": "prepare", "costPer": "call"}, {"task": "cv_fit", "stage": "prepare"}],
                 "providers": [{"provider": "anthropic", "name": "Anthropic", "state": "unchecked", "hint": "AbCd",
                                "modelsAsOf": null, "webSearch": true}],
                 "estimate": {"vacancies": 100, "followsEffort": false}}""");
    }

    @Test
    void getOptions_noAgentHasCalled_hasNoLastCall() {
        assertThat(mvc.get().uri("/api/model/options"))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.agent.lastCallAt")
                .isNull();
    }

    @Test
    void getOptions_afterACallOfATool_saysWhenTheAgentCalled() {
        new McpCalls(mvc).call("runs_last", Map.of());

        assertThat(mvc.get().uri("/api/model/options"))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.agent.lastCallAt")
                .isNotNull();
    }

    private MvcTestResult put(String uri, String body) {
        return mvc.put()
                .uri(uri)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .exchange();
    }

    @Test
    void deleteProvider_planOnIt_isRefusedUntilItsTasksAreReleased() {
        put(PLAN, PLAN_JSON);

        assertThat(mvc.delete().uri(PROVIDER)).hasStatus(HttpStatus.CONFLICT);
        assertThat(mvc.delete().uri(PROVIDER + "?release=true")).hasStatus(HttpStatus.NO_CONTENT);

        assertThat(mvc.get().uri(PLAN)).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"tasks": [
                   {"task": "card_check", "choice": "off"}, {"task": "hard_rules", "choice": "unset"},
                   {"task": "rejection_check", "choice": "off"}, {"task": "company_briefs", "choice": "off"},
                   {"task": "rating", "choice": "unset"}, {"task": "translation", "choice": "off"},
                   {"task": "cv_review", "choice": "off"}, {"task": "cv_fit", "choice": "off"}],
                 "evaluate": "agent", "version": 1}""");
    }
}
