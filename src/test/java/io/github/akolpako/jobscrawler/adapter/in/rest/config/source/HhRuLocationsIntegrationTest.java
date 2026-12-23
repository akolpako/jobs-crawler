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
class HhRuLocationsIntegrationTest {

    private static final String RUSSIA_IN_RUSSIAN = """
            {"language": "ru", "zone": "Europe/Moscow", "countries": ["RU"], "keywords": ["java"],
             "titleRules": {"pass": ["java"], "fail": []},
             "criteria": {"hardRules": [], "plus": [{"n": 1, "text": "Kotlin in the stack.", "weight": 3}], "minus": []},
             "sources": [{"id": "hhru", "enabled": true}],
             "schedule": {"enabled": false}}""";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private ConfigureUseCase configure;

    @MockitoBean
    private TownFileSource towns;

    @BeforeEach
    void onboardRussiaInRussian() throws IOException {
        configure.addMissingSources();
        given(towns.open(anyString())).willThrow(new IOException("offline"));
        assertThat(mvc.post()
                        .uri("/api/onboarding")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(RUSSIA_IN_RUSSIAN))
                .hasStatus2xxSuccessful();
    }

    @Test
    void put_townTheSiteDoesNotKnow_isRefusedInTheMainLanguage() throws UnsupportedEncodingException {
        MvcTestResult result = putLocation("Химки");

        ProblemAssert.assertThat(result)
                .isProblem(
                        HttpStatus.BAD_REQUEST,
                        "hh.ru ищет во всей России, в Москве, в Санкт-Петербурге или в одном из регионов, которые"
                                + " программа знает по названию, а не в «Химки». Для любого другого места укажите Россию");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Россия", "Москва", "Московская область", "Saint Petersburg"})
    void put_russiaOrARegion_isSaved(String location) throws UnsupportedEncodingException {
        assertThat(putLocation(location)).hasStatusOk();

        assertThat(mvc.get().uri("/api/sources"))
                .bodyJson()
                .extractingPath("$[?(@.id == 'hhru')].locations[*].query")
                .isEqualTo(List.of(location));
    }

    private MvcTestResult putLocation(String location) throws UnsupportedEncodingException {
        String sources = mvc.get().uri("/api/sources").exchange().getResponse().getContentAsString();
        Number version = JsonPath.<List<Number>>read(sources, "$[?(@.id == 'hhru')].version")
                .getFirst();
        return mvc.put()
                .uri("/api/sources/hhru")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"id": "hhru", "enabled": true, "keywords": ["java"],
                         "locations": [{"query": "%s", "placeId": null}],
                         "limits": {"requestsPerDay": 200, "minIntervalMinutes": 60, "pagesPerQuery": 2,
                                    "textsPerRun": 20, "pauseMs": 5000},
                         "version": %d}""".formatted(location, version.longValue()))
                .exchange();
    }
}
