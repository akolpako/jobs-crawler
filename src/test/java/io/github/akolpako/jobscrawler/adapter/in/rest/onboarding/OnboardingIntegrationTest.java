package io.github.akolpako.jobscrawler.adapter.in.rest.onboarding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import io.github.akolpako.jobscrawler.EmbeddedMongoConfiguration;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ProblemAssert;
import io.github.akolpako.jobscrawler.application.port.in.config.ConfigureUseCase;
import io.github.akolpako.jobscrawler.application.port.out.place.TownFileSource;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@SpringBootTest
@AutoConfigureMockMvc
@Import(EmbeddedMongoConfiguration.class)
class OnboardingIntegrationTest {

    private static final long TOWN_FILE_WAIT_MS = 5000;

    private static final String ONBOARDING = """
            {"language": "de", "zone": "Europe/Zurich", "countries": ["CH"], "keywords": ["java"],
             "titleRules": {"pass": ["java"], "fail": ["junior"]},
             "criteria": {"hardRules": [{"label": "Level", "fail": "Junior only."}],
                          "plus": [{"n": 1, "text": "Kotlin in the stack.", "weight": 3}], "minus": []},
             "sources": [{"id": "linkedin", "enabled": true}, {"id": "jobsch", "enabled": true}],
             "schedule": {"enabled": false}}""";

    private static final String SPAIN_WITH_JOBSCH = """
            {"language": "en", "zone": "Mars/Olympus", "countries": ["ES"], "keywords": ["java"],
             "titleRules": {"pass": ["java"], "fail": []},
             "criteria": {"hardRules": [], "plus": [{"n": 1, "text": "Kotlin in the stack.", "weight": 3}], "minus": []},
             "sources": [{"id": "linkedin", "enabled": true}, {"id": "jobsch", "enabled": true}],
             "schedule": {"enabled": false}}""";
    private static final String SPAIN = SPAIN_WITH_JOBSCH.replace(
            "{\"id\": \"jobsch\", \"enabled\": true}", "{\"id\": \"jobsch\", \"enabled\": false}");

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private ConfigureUseCase configure;

    @MockitoBean
    private TownFileSource towns;

    @BeforeEach
    void startAsAfterAFirstStart() throws IOException {
        configure.addMissingSources();
        given(towns.open(anyString())).willThrow(new IOException("offline"));
    }

    @Test
    void onboard_emptyStore_isConfiguredAfterwards() {
        assertThat(mvc.get().uri("/api/onboarding")).bodyJson().isStrictlyEqualTo("""
                {"needed": true, "vacancies": 0}""");

        assertThat(mvc.post()
                        .uri("/api/onboarding")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ONBOARDING))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("""
                        {"criteriaVersion": 1, "settings": {"language": "de", "reevaluateDays": 60}}""");

        assertThat(mvc.get().uri("/api/settings")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"titleRules": {"pass": ["java"], "fail": ["junior"]}, "schedule": {"enabled": false}}""");
        assertThat(mvc.get().uri("/api/sources")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                [{"id": "hhru", "enabled": false, "keywords": [], "locations": [], "countries": ["RU"],
                  "limits": {"pagesPerQuery": 2, "textsPerRun": 20, "pauseMs": 5000,
                             "minIntervalMinutes": 60, "requestsPerDay": 200}},
                 {"id": "jobsch", "enabled": true, "keywords": ["java"], "locations": [], "countries": ["CH"]},
                 {"id": "linkedin", "enabled": true, "keywords": ["java"],
                  "locations": [{"query": "Switzerland"}], "countries": []},
                 {"id": "swissdevjobs", "enabled": false, "countries": ["CH"]},
                 {"id": "tecnoempleo", "enabled": false, "keywords": [], "locations": [], "countries": ["ES"],
                  "limits": {"pagesPerQuery": 3, "textsPerRun": 100, "pauseMs": 5000,
                             "minIntervalMinutes": 60, "requestsPerDay": 300}}]""");
        assertThat(mvc.get().uri("/api/criteria")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"version": 1}""");
        assertThat(mvc.get().uri("/api/onboarding")).bodyJson().isLenientlyEqualTo("""
                {"needed": false}""");
    }

    @Test
    void countries_withoutSettings_areThePresetsByCode() {
        assertThat(mvc.get().uri("/api/onboarding/countries"))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$[*].code")
                .isEqualTo(List.of("CH", "ES", "RU"));
    }

    @Test
    void onboard_spainWithASwissSite_isRefusedWithoutWriting() {
        MvcTestResult result = mvc.post()
                .uri("/api/onboarding")
                .contentType(MediaType.APPLICATION_JSON)
                .content(SPAIN_WITH_JOBSCH)
                .exchange();

        ProblemAssert.assertThat(result)
                .isProblem(
                        HttpStatus.BAD_REQUEST,
                        "Onboarding, part sources: Source jobsch searches only outside the chosen countries;"
                                + " its countries: CH");
        assertThat(mvc.get().uri("/api/sources")).bodyJson().isLenientlyEqualTo("""
                [{"id": "hhru", "enabled": false},
                 {"id": "jobsch", "enabled": false, "keywords": []},
                 {"id": "linkedin", "enabled": false, "keywords": [], "locations": []},
                 {"id": "swissdevjobs", "enabled": false},
                 {"id": "tecnoempleo", "enabled": false}]""");
        assertThat(mvc.get().uri("/api/onboarding")).bodyJson().isLenientlyEqualTo("""
                {"needed": true}""");
    }

    @Test
    void onboard_spain_writesSpanishSuffixesAndMadrid() {
        mvc.post()
                .uri("/api/onboarding")
                .contentType(MediaType.APPLICATION_JSON)
                .content(SPAIN)
                .exchange();

        assertThat(mvc.get().uri("/api/settings")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"companySuffixes": ["S.L.", "S.L.U.", "S.A.", "SL", "SLU", "SA", "Ltd", "Inc"],
                 "schedule": {"zone": "Europe/Madrid"}}""");
    }

    @Test
    void onboard_spain_downloadsTheTownsOfSpain() throws IOException {
        mvc.post()
                .uri("/api/onboarding")
                .contentType(MediaType.APPLICATION_JSON)
                .content(SPAIN)
                .exchange();

        verify(towns, timeout(TOWN_FILE_WAIT_MS)).open("ES");
    }
}
