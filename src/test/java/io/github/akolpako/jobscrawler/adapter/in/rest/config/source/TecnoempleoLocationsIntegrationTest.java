package io.github.akolpako.jobscrawler.adapter.in.rest.config.source;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;

import com.jayway.jsonpath.JsonPath;
import io.github.akolpako.jobscrawler.EmbeddedMongoConfiguration;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ProblemAssert;
import io.github.akolpako.jobscrawler.application.port.in.config.ConfigureUseCase;
import io.github.akolpako.jobscrawler.application.port.out.place.TownFileSource;
import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
class TecnoempleoLocationsIntegrationTest {

    private static final String SPAIN_IN_GERMAN = """
            {"language": "de", "zone": "Europe/Madrid", "countries": ["ES"], "keywords": ["java"],
             "titleRules": {"pass": ["java"], "fail": []},
             "criteria": {"hardRules": [], "plus": [{"n": 1, "text": "Kotlin in the stack.", "weight": 3}], "minus": []},
             "sources": [{"id": "tecnoempleo", "enabled": true}],
             "schedule": {"enabled": false}}""";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private ConfigureUseCase configure;

    @MockitoBean
    private TownFileSource towns;

    @BeforeEach
    void onboardSpainInGerman() throws IOException {
        configure.addMissingSources();
        given(towns.open(anyString())).willThrow(new IOException("offline"));
        assertThat(mvc.post()
                        .uri("/api/onboarding")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(SPAIN_IN_GERMAN))
                .hasStatus2xxSuccessful();
    }

    @Test
    void put_townThatIsNoProvince_isRefusedInTheMainLanguage() throws UnsupportedEncodingException {
        MvcTestResult result = putLocation("Getafe");

        ProblemAssert.assertThat(result)
                .isProblem(
                        HttpStatus.BAD_REQUEST,
                        "Tecnoempleo sucht in einer Provinz Spaniens, in einer Region aus einer Provinz oder in ganz"
                                + " Spanien, nicht in „Getafe“");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Madrid", "Comunidad de Madrid", "Spain"})
    void put_provinceRegionOrSpain_isSaved(String location) throws UnsupportedEncodingException {
        assertThat(putLocation(location)).hasStatusOk();

        assertThat(mvc.get().uri("/api/sources"))
                .bodyJson()
                .extractingPath("$[?(@.id == 'tecnoempleo')].locations[*].query")
                .isEqualTo(List.of(location));
    }

    private MvcTestResult putLocation(String location) throws UnsupportedEncodingException {
        String sources = mvc.get().uri("/api/sources").exchange().getResponse().getContentAsString();
        Number version = JsonPath.<List<Number>>read(sources, "$[?(@.id == 'tecnoempleo')].version")
                .getFirst();
        return mvc.put()
                .uri("/api/sources/tecnoempleo")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"id": "tecnoempleo", "enabled": true, "keywords": ["java"],
                         "locations": [{"query": "%s", "placeId": null}],
                         "limits": {"requestsPerDay": 300, "minIntervalMinutes": 60, "pagesPerQuery": 3,
                                    "textsPerRun": 100, "pauseMs": 5000},
                         "version": %d}""".formatted(location, version.longValue()))
                .exchange();
    }
}
