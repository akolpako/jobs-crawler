package io.github.akolpako.jobscrawler.adapter.in.rest.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ProblemAssert;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestSliceTest;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.CriteriaSaved;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.ManageCriteriaUseCase;
import io.github.akolpako.jobscrawler.application.port.in.shared.SettingsNotConfiguredException;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.HardRule;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Rule;
import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import io.github.akolpako.jobscrawler.domain.fixture.CriteriaFixture;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@RestSliceTest
class CriteriaControllerTest {

    private static final Instant CREATED_AT = Instant.parse("2026-11-15T08:00:00Z");
    private static final Criteria CRITERIA = CriteriaFixture.create()
            .withHardRules(
                    new HardRule(
                            "language", "Language B2+", "German B2+", "German text, no language stated", "English"),
                    new HardRule("office", "Office", null, "Office days not stated", null))
            .withPlus(new Rule(1, "Lead scope", 2))
            .withMinus(new Rule(1, "Consulting or body leasing", -1, "Consulting"))
            .withNotes("Be strict.")
            .build();
    private static final String CRITERIA_JSON = """
            {"hardRules": [{"key": "language", "label": "Language B2+", "fail": "German B2+",
                            "unclear": "German text, no language stated", "pass": "English",
                            "countries": []},
                           {"key": "office", "label": "Office", "fail": null, "unclear": "Office days not stated",
                            "pass": null, "countries": []}],
             "plus": [{"n": 1, "text": "Lead scope", "weight": 2, "label": null}],
             "minus": [{"n": 1, "text": "Consulting or body leasing", "weight": -1, "label": "Consulting"}],
             "notes": "Be strict.", "version": 3}""";
    private static final String SCALE_JSON = """
            "lowest": -1, "highest": 2,
             "bands": [{"key": "green", "label": "Green", "from": 80, "to": 100},
                       {"key": "yellow", "label": "Yellow", "from": 50, "to": 79},
                       {"key": "red", "label": "Red", "from": 0, "to": 49}],
             "notes\"""";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private ManageCriteriaUseCase criteria;

    @Test
    void active_saved_returnsVersionWithWeightsAndBands() {
        given(criteria.active()).willReturn(Optional.of(new CriteriaVersion(3, CREATED_AT, CRITERIA)));

        assertThat(mvc.get().uri("/api/criteria"))
                .hasStatusOk()
                .bodyJson()
                .isStrictlyEqualTo(CRITERIA_JSON
                        .replace(
                                "{\"hardRules\"",
                                "{\"version\": 3, \"createdAt\": \"2026-11-15T08:00:00Z\", \"hardRules\"")
                        .replace("\"notes\"", SCALE_JSON));
    }

    @Test
    void active_none_returnsNotFound() {
        given(criteria.active()).willReturn(Optional.empty());

        ProblemAssert.assertThat(mvc.get().uri("/api/criteria"))
                .isProblem(HttpStatus.NOT_FOUND, "Criteria are not configured yet");
    }

    @Test
    void versions_several_returnsThemNewestFirst() {
        given(criteria.versions())
                .willReturn(List.of(
                        new CriteriaVersion(2, CREATED_AT, CRITERIA), new CriteriaVersion(1, CREATED_AT, CRITERIA)));

        assertThat(mvc.get().uri("/api/criteria/versions"))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$[*].version")
                .asArray()
                .containsExactly(2, 1);
    }

    @Test
    void reevaluation_returnsCount() {
        given(criteria.reevaluationCount()).willReturn(12);

        assertThat(mvc.get().uri("/api/criteria/reevaluation"))
                .hasStatusOk()
                .bodyJson()
                .isStrictlyEqualTo("{\"count\": 12}");
    }

    @Test
    void save_withoutReevaluation_savesAndReturnsNewVersion() {
        given(criteria.saveOver(3, CRITERIA, false))
                .willReturn(new CriteriaSaved(new CriteriaVersion(4, CREATED_AT, CRITERIA), 0, 5));

        assertThat(mvc.put()
                        .uri("/api/criteria?reevaluate=false")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CRITERIA_JSON))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("""
                        {"version": {"version": 4}, "reevaluated": 0, "rescored": 5}""");
    }

    @Test
    void save_byDefault_reevaluates() {
        given(criteria.saveOver(anyInt(), any(), anyBoolean()))
                .willReturn(new CriteriaSaved(new CriteriaVersion(4, CREATED_AT, CRITERIA), 7, 0));

        mvc.put()
                .uri("/api/criteria")
                .contentType(MediaType.APPLICATION_JSON)
                .content(CRITERIA_JSON)
                .exchange();

        verify(criteria).saveOver(3, CRITERIA, true);
    }

    @Test
    void save_minusWithPositiveWeight_returnsBadRequest() {
        ProblemAssert.assertThat(mvc.put()
                        .uri("/api/criteria")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CRITERIA_JSON.replace("leasing\", \"weight\": -1", "leasing\", \"weight\": 1")))
                .isProblem(HttpStatus.BAD_REQUEST, "Invalid criteria: Minus 1 has a positive weight 1");
        verifyNoInteractions(criteria);
    }

    @Test
    void save_ruleWithoutWeight_returnsBadRequest() {
        ProblemAssert.assertThat(mvc.put()
                        .uri("/api/criteria")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CRITERIA_JSON.replace("\"Lead scope\", \"weight\": 2", "\"Lead scope\"")))
                .isProblem(HttpStatus.BAD_REQUEST, "plus[].weight is required");
    }

    @Test
    void save_ruleWithoutText_returnsBadRequest() {
        ProblemAssert.assertThat(mvc.put()
                        .uri("/api/criteria")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CRITERIA_JSON.replace("\"text\": \"Lead scope\", ", "")))
                .isProblem(HttpStatus.BAD_REQUEST, "plus[].text is required");
    }

    @Test
    void save_newRulesWithoutKeys_getKeysMadeOfTheirLabels() {
        given(criteria.saveOver(anyInt(), any(), anyBoolean()))
                .willReturn(new CriteriaSaved(new CriteriaVersion(4, CREATED_AT, CRITERIA), 0, 0));
        String body = CRITERIA_JSON
                .replace("{\"key\": \"office\", \"label\": \"Office\"", "{\"label\": \"Office days\"")
                .replace("\"hardRules\": [", """
                        "hardRules": [{"label": "Language", "unclear": "Language not stated"},""");

        mvc.put()
                .uri("/api/criteria")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .exchange();

        ArgumentCaptor<Criteria> saved = ArgumentCaptor.forClass(Criteria.class);
        verify(criteria).saveOver(eq(3), saved.capture(), eq(true));
        assertThat(saved.getValue().hardRules())
                .extracting(HardRule::key)
                .containsExactly("language_2", "language", "office_days");
    }

    @Test
    void save_hardRuleWithoutFailOrUnclear_returnsBadRequest() {
        ProblemAssert.assertThat(mvc.put()
                        .uri("/api/criteria")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CRITERIA_JSON.replace("\"unclear\": \"Office days not stated\"", "\"unclear\": null")))
                .isProblem(
                        HttpStatus.BAD_REQUEST, "Invalid criteria: Hard rule 'Office' needs 'fail', 'unclear' or both");
    }

    @Test
    void save_hardRuleWithoutLabel_returnsBadRequest() {
        ProblemAssert.assertThat(mvc.put()
                        .uri("/api/criteria")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CRITERIA_JSON.replace("\"label\": \"Office\", ", "")))
                .isProblem(HttpStatus.BAD_REQUEST, "hardRules[].label is required");
    }

    @Test
    void save_withoutVersion_returnsBadRequest() {
        ProblemAssert.assertThat(mvc.put()
                        .uri("/api/criteria")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CRITERIA_JSON.replace(", \"version\": 3", "")))
                .isProblem(HttpStatus.BAD_REQUEST, "version is required");
        verifyNoInteractions(criteria);
    }

    @Test
    void save_anotherVersionActive_returnsConflict() {
        given(criteria.saveOver(3, CRITERIA, true))
                .willThrow(new ConcurrentUpdateException(StoreRefusal.CRITERIA_CHANGED.with()));

        ProblemAssert.assertThat(mvc.put()
                        .uri("/api/criteria")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CRITERIA_JSON))
                .isProblem(HttpStatus.CONFLICT, "Criteria changed since they were read");
    }

    @Test
    void save_settingsMissing_returnsConflict() {
        given(criteria.saveOver(3, CRITERIA, true)).willThrow(new SettingsNotConfiguredException());

        ProblemAssert.assertThat(mvc.put()
                        .uri("/api/criteria")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CRITERIA_JSON))
                .isProblem(
                        HttpStatus.CONFLICT,
                        "Settings are not configured: finish the onboarding or import a config archive first");
    }
}
