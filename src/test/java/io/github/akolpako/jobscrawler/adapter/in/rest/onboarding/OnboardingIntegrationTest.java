package io.github.akolpako.jobscrawler.adapter.in.rest.onboarding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;

import io.github.akolpako.jobscrawler.EmbeddedMongoConfiguration;
import io.github.akolpako.jobscrawler.application.port.in.config.ConfigureUseCase;
import io.github.akolpako.jobscrawler.application.port.out.place.TownFileSource;
import java.io.IOException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@SpringBootTest
@AutoConfigureMockMvc
@Import(EmbeddedMongoConfiguration.class)
class OnboardingIntegrationTest {

    private static final String ONBOARDING = """
            {"language": "de", "zone": "Europe/Zurich", "countries": ["CH"], "keywords": ["java"],
             "titleRules": {"pass": ["java"], "fail": ["junior"]},
             "criteria": {"hardRules": [{"label": "Level", "fail": "Junior only."}],
                          "plus": [{"n": 1, "text": "Kotlin in the stack.", "weight": 3}], "minus": []},
             "sources": [{"id": "linkedin", "enabled": true}, {"id": "jobsch", "enabled": true}],
             "schedule": {"enabled": false}}""";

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
                [{"id": "jobsch", "enabled": true, "keywords": ["java"], "locations": [], "countries": ["CH"]},
                 {"id": "linkedin", "enabled": true, "keywords": ["java"],
                  "locations": [{"query": "Switzerland"}], "countries": []},
                 {"id": "swissdevjobs", "enabled": false, "countries": ["CH"]}]""");
        assertThat(mvc.get().uri("/api/criteria")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"version": 1}""");
        assertThat(mvc.get().uri("/api/onboarding")).bodyJson().isLenientlyEqualTo("""
                {"needed": false}""");
    }
}
