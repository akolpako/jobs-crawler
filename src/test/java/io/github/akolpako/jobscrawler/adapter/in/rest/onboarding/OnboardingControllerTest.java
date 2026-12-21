package io.github.akolpako.jobscrawler.adapter.in.rest.onboarding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ProblemAssert;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestSliceTest;
import io.github.akolpako.jobscrawler.adapter.in.scheduler.ServerSchedule;
import io.github.akolpako.jobscrawler.application.port.in.onboarding.CriteriaDraft;
import io.github.akolpako.jobscrawler.application.port.in.onboarding.HardRuleDraft;
import io.github.akolpako.jobscrawler.application.port.in.onboarding.InvalidPartException;
import io.github.akolpako.jobscrawler.application.port.in.onboarding.OnboardUseCase;
import io.github.akolpako.jobscrawler.application.port.in.onboarding.Onboarded;
import io.github.akolpako.jobscrawler.application.port.in.onboarding.Onboarding;
import io.github.akolpako.jobscrawler.application.port.in.onboarding.OnboardingStatus;
import io.github.akolpako.jobscrawler.application.port.in.onboarding.RuleDraft;
import io.github.akolpako.jobscrawler.application.port.in.onboarding.SourceChoice;
import io.github.akolpako.jobscrawler.domain.fixture.CountryPresetFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SettingsFixture;
import io.github.akolpako.jobscrawler.domain.place.PlaceRefusal;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.MessageKey;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@RestSliceTest
class OnboardingControllerTest {

    private static final String BODY = """
            {"language": "ru", "zone": "Europe/Zurich", "countries": ["CH"], "keywords": ["java", "spring boot"],
             "titleRules": {"pass": ["java", "developer"], "fail": ["junior", "praktik*"]},
             "criteria": {"hardRules": [{"key": "level", "label": "Level", "fail": "Junior only.", "pass": null},
                                         {"key": "country", "label": "Country", "fail": "Outside.", "countries": ["CH"]}],
                          "plus": [{"n": 1, "text": "Kotlin.", "weight": 3, "label": null}],
                          "minus": [{"n": 1, "text": "Frontend.", "weight": -2, "label": null}],
                          "notes": "Be strict."},
             "sources": [{"id": "linkedin", "enabled": true}, {"id": "jobsch", "enabled": false}],
             "schedule": {"enabled": true}}""";
    private static final Onboarding COMMAND = new Onboarding(
            "ru",
            "Europe/Zurich",
            List.of("CH"),
            List.of("java", "spring boot"),
            List.of("java", "developer"),
            List.of("junior", "praktik*"),
            new CriteriaDraft(
                    List.of(
                            new HardRuleDraft("level", "Level", "Junior only.", null, null, List.of()),
                            new HardRuleDraft("country", "Country", "Outside.", null, null, List.of("CH"))),
                    List.of(new RuleDraft(1, "Kotlin.", 3, null)),
                    List.of(new RuleDraft(1, "Frontend.", -2, null)),
                    "Be strict."),
            List.of(new SourceChoice("linkedin", true), new SourceChoice("jobsch", false)),
            true);
    private static final MessageKey ALREADY_CONFIGURED = () -> "onboarding.already_configured";
    private static final MessageKey INVALID_PART = () -> "onboarding.invalid_part";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private OnboardUseCase onboard;

    @Autowired
    private ServerSchedule serverSchedule;

    @Test
    void get_returnsWhetherNeededAndTheVacancies() {
        given(onboard.status()).willReturn(new OnboardingStatus(true, 240));

        assertThat(mvc.get().uri("/api/onboarding")).hasStatusOk().bodyJson().isStrictlyEqualTo("""
                {"needed": true, "vacancies": 240}""");
    }

    @Test
    void getCountries_returnsWhatThePagesShowWithoutServerFields() {
        given(onboard.countries()).willReturn(List.of(CountryPresetFixture.es().build()));

        assertThat(mvc.get().uri("/api/onboarding/countries"))
                .hasStatusOk()
                .bodyJson()
                .isStrictlyEqualTo("""
                [{"code": "ES", "zone": "Europe/Madrid", "currency": "EUR", "languages": ["es"],
                  "searchWords": ["desarrollador", "programador", "ingeniero de software", "desarrollador backend"],
                  "passWords": ["desarrollador", "desarrolladora", "programador", "programadora", "ingeniero",
                                "ingeniera", "arquitecto", "arquitecta"],
                  "levelFailWords": ["prácticas", "practicas", "becari*"],
                  "firstFail": ["prácticas", "practicas"]}]""");
    }

    @Test
    void post_passesTheAnswersOn() {
        given(onboard.onboard(any()))
                .willReturn(
                        new Onboarded(SettingsFixture.create().withVersion(0L).build(), 1));

        mvc.post()
                .uri("/api/onboarding")
                .contentType(MediaType.APPLICATION_JSON)
                .content(BODY)
                .exchange();

        verify(onboard).onboard(COMMAND);
    }

    @Test
    void post_answersSettingsAndCriteriaVersion() {
        given(onboard.onboard(COMMAND))
                .willReturn(
                        new Onboarded(SettingsFixture.create().withVersion(0L).build(), 3));

        assertThat(mvc.post()
                        .uri("/api/onboarding")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("""
                        {"criteriaVersion": 3, "settings": {"version": 0}}""");
    }

    @Test
    void post_serverRunsTheSchedule_answersSoWithTheSettings() {
        given(serverSchedule.runs()).willReturn(true);
        given(onboard.onboard(COMMAND))
                .willReturn(
                        new Onboarded(SettingsFixture.create().withVersion(0L).build(), 3));

        assertThat(mvc.post()
                        .uri("/api/onboarding")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("""
                        {"settings": {"scheduleRuns": true}}""");
    }

    @Test
    void post_invalidPart_returnsBadRequestNamingThePart() {
        given(onboard.onboard(COMMAND))
                .willThrow(new InvalidPartException(
                        "countries",
                        INVALID_PART.with("countries", PlaceRefusal.UNKNOWN_COUNTRY.with("XX")),
                        new IllegalArgumentException("XX")));

        MvcTestResult result = mvc.post()
                .uri("/api/onboarding")
                .contentType(MediaType.APPLICATION_JSON)
                .content(BODY)
                .exchange();

        ProblemAssert.assertThat(result)
                .isProblem(HttpStatus.BAD_REQUEST, "Onboarding, part countries: Not an ISO 3166 country code: XX");
        assertThat(result).bodyJson().extractingPath("$.part").isEqualTo("countries");
    }

    @Test
    void post_alreadyConfigured_returnsConflict() {
        given(onboard.onboard(COMMAND)).willThrow(new IllegalTransitionException(ALREADY_CONFIGURED.with()));

        ProblemAssert.assertThat(mvc.post()
                        .uri("/api/onboarding")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(BODY))
                .isProblem(HttpStatus.CONFLICT, "Settings are configured already, for example in another tab");
    }
}
