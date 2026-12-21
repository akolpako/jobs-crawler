package io.github.akolpako.jobscrawler.adapter.in.rest.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ProblemAssert;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestSliceTest;
import io.github.akolpako.jobscrawler.application.port.in.model.ConfigureModelUseCase;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.domain.fixture.ModelSettingsFixture;
import io.github.akolpako.jobscrawler.domain.model.ModelSettings;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@RestSliceTest
class ModelSettingsControllerTest {

    private static final String DEFAULT_JSON = """
            {"provider": "anthropic", "mode": "auto", "tier": "balanced", "smallModel": null, "largeModel": null,
             "briefs": true, "translate": true, "cvAdvice": true, "limits": {"vacanciesPerStage": 100, "costUsd": 0.00},
             "version": null}""";
    private static final String MANUAL_JSON = """
            {"provider": "anthropic", "mode": "manual", "tier": null, "smallModel": "claude-haiku-5-5",
             "largeModel": "claude-opus-5-5", "briefs": false, "translate": true, "cvAdvice": true,
             "limits": {"vacanciesPerStage": 50, "costUsd": 0.75}, "version": 3}""";
    private static final ModelSettings MANUAL = ModelSettingsFixture.create()
            .withModels("claude-haiku-5-5", "claude-opus-5-5")
            .withVersion(3L)
            .build();
    private static final String CHOICE_INVALID =
            "The choice of models is incomplete: auto takes a tier and no models, manual takes smallModel and largeModel and no tier";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private ConfigureModelUseCase configure;

    @Test
    void get_nothingSaved_returnsAutoBalancedWithoutLimitByMoney() {
        given(configure.settings()).willReturn(ModelSettings.DEFAULT);

        assertThat(mvc.get().uri("/api/model/settings"))
                .hasStatusOk()
                .bodyJson()
                .isStrictlyEqualTo(DEFAULT_JSON);
    }

    @Test
    void put_manual_savesIt() {
        given(configure.saveSettings(MANUAL)).willReturn(MANUAL.withVersion(4L));

        assertThat(put(MANUAL_JSON))
                .hasStatusOk()
                .bodyJson()
                .isStrictlyEqualTo(MANUAL_JSON.replace("\"version\": 3", "\"version\": 4"));
    }

    @Test
    void put_cvAdviceOff_savesIt() {
        given(configure.saveSettings(any())).willReturn(MANUAL);

        put(MANUAL_JSON.replace("\"cvAdvice\": true", "\"cvAdvice\": false"));

        verify(configure)
                .saveSettings(ModelSettingsFixture.create()
                        .withModels("claude-haiku-5-5", "claude-opus-5-5")
                        .withCvAdvice(false)
                        .withVersion(3L)
                        .build());
    }

    @Test
    void put_withoutCvAdvice_savesItOn() {
        given(configure.saveSettings(any())).willReturn(MANUAL);

        put(MANUAL_JSON.replace("\"cvAdvice\": true,", ""));

        verify(configure).saveSettings(MANUAL);
    }

    @Test
    void put_defaultsBeforeFirstSave_savesThemWithoutVersion() {
        put(DEFAULT_JSON);

        verify(configure).saveSettings(ModelSettings.DEFAULT);
    }

    @Test
    void put_staleVersion_returnsConflict() {
        given(configure.saveSettings(MANUAL))
                .willThrow(new ConcurrentUpdateException(StoreRefusal.MODEL_SETTINGS_CHANGED.with()));

        ProblemAssert.assertThat(put(MANUAL_JSON))
                .isProblem(HttpStatus.CONFLICT, "AI settings changed since they were read, or are gone");
    }

    @Test
    void put_firstSaveLostToAnother_saysWhatHappened() {
        given(configure.saveSettings(MANUAL))
                .willThrow(new ConcurrentUpdateException(StoreRefusal.MODEL_SETTINGS_STORED.with()));

        ProblemAssert.assertThat(put(MANUAL_JSON))
                .isProblem(
                        HttpStatus.CONFLICT,
                        "The AI settings were saved first elsewhere, for example in another tab: yours are not saved");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            "mode": "auto", "tier": null, "smallModel": null, "largeModel": null
            "mode": "auto", "tier": "quality", "smallModel": "claude-haiku-5-5", "largeModel": null
            "mode": "manual", "tier": null, "smallModel": "claude-haiku-5-5", "largeModel": null
            "mode": "manual", "tier": "economy", "smallModel": "claude-haiku-5-5", "largeModel": "claude-opus-5-5"
            """)
    void put_wrongCombination_returnsChoiceInvalid(String choice) {
        ProblemAssert.assertThat(put(withChoice(choice))).isProblem(HttpStatus.BAD_REQUEST, CHOICE_INVALID);
    }

    @Test
    void put_wrongCombination_savesNothing() {
        put(withChoice("\"mode\": \"auto\", \"tier\": null, \"smallModel\": null, \"largeModel\": null"));

        verify(configure, never()).saveSettings(any());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            "mode": "auto", "tier": "cheap"         | Unknown tier 'cheap'
            "mode": "always", "tier": "balanced"    | Unknown mode 'always'
            "tier": "balanced"                      | mode is required
            """)
    void put_badKeys_returnsBadRequest(String choice, String detail) {
        ProblemAssert.assertThat(put(withChoice(choice))).isProblem(HttpStatus.BAD_REQUEST, detail);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            {"vacanciesPerStage": 0, "costUsd": 2}       | limits.vacanciesPerStage must be from 1 to 1000
            {"vacanciesPerStage": 10, "costUsd": 1001}   | limits.costUsd must be from 0 to 1000.00 dollars, at most in cents
            {"vacanciesPerStage": 10}                    | limits.costUsd is required
            """)
    void put_badLimits_returnsBadRequest(String limits, String detail) {
        ProblemAssert.assertThat(put(DEFAULT_JSON.replace("{\"vacanciesPerStage\": 100, \"costUsd\": 0.00}", limits)))
                .isProblem(HttpStatus.BAD_REQUEST, detail);
    }

    private static String withChoice(String choice) {
        return "{\"provider\": \"anthropic\", " + choice
                + ", \"briefs\": true, \"translate\": true,"
                + " \"limits\": {\"vacanciesPerStage\": 100, \"costUsd\": 2}, \"version\": 1}";
    }

    private MvcTestResult put(String body) {
        return mvc.put()
                .uri("/api/model/settings")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .exchange();
    }
}
