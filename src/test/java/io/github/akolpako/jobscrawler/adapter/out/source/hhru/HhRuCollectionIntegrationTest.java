package io.github.akolpako.jobscrawler.adapter.out.source.hhru;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import io.github.akolpako.jobscrawler.EmbeddedMongoConfiguration;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectCommand;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectUseCase;
import io.github.akolpako.jobscrawler.application.port.out.config.SettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.config.SourceConfigRepository;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.domain.config.StoredTitle;
import io.github.akolpako.jobscrawler.domain.config.TitleRules;
import io.github.akolpako.jobscrawler.domain.fixture.SettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SourceConfigFixture;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunCounters;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import java.io.IOException;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpRequest;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

@SpringBootTest(properties = "spring.main.allow-bean-definition-overriding=true")
@Import(EmbeddedMongoConfiguration.class)
class HhRuCollectionIntegrationTest {

    @Autowired
    private CollectUseCase collect;

    @Autowired
    private SettingsRepository settings;

    @Autowired
    private SourceConfigRepository sources;

    @Autowired
    private RunRepository runs;

    @Autowired
    private VacancyRepository vacancies;

    @TestBean(name = "hhRuSource")
    private HhRuSource source;

    static HhRuSource source() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer.bindTo(builder)
                .build()
                .expect(ExpectedCount.manyTimes(), request -> {})
                .andRespond(HhRuCollectionIntegrationTest::pageOfTheSite);
        return new HhRuSource(builder, Clock.systemUTC());
    }

    @BeforeEach
    void storeSettingsForTwoPages() {
        settings.save(SettingsFixture.create()
                .withTitleRules(new TitleRules(List.of("разработчик", "программист"), List.of(), List.of()))
                .build());
        sources.save(SourceConfigFixture.create()
                .withId("hhru")
                .withPagesPerQuery(2)
                .withPauseMs(0)
                .build());
    }

    @Test
    void collect_cardOnTwoPages_storesItOnce() {
        Run run = collected();

        assertThat(run.status()).isEqualTo(RunStatus.OK);
        assertThat(run.counters())
                .extracting(RunCounters::saved, RunCounters::fetched)
                .containsExactly(4, 4);
        assertThat(vacancies.findTitles())
                .extracting(StoredTitle::title)
                .doesNotHaveDuplicates()
                .hasSize(4);
    }

    @Test
    void collect_secondTime_storesNothingNew() {
        collected();

        Run second = collected();

        assertThat(second.status()).isEqualTo(RunStatus.OK);
        assertThat(second.counters())
                .extracting(RunCounters::saved, RunCounters::fetched)
                .containsExactly(0, 0);
        assertThat(vacancies.findTitles()).hasSize(4);
    }

    private Run collected() {
        String id = collect.start(new CollectCommand("hhru", false)).getFirst();
        return await().atMost(Duration.ofSeconds(30))
                .until(() -> runs.findById(id).orElseThrow(), run -> run.status() != RunStatus.RUNNING);
    }

    private static ClientHttpResponse pageOfTheSite(ClientHttpRequest request) throws IOException {
        return withSuccess(body(request.getURI()), MediaType.parseMediaType("text/html; charset=UTF-8"))
                .createResponse(request);
    }

    private static String body(URI address) throws IOException {
        if (address.getPath().startsWith("/vacancy/")) {
            String number = address.getPath().substring("/vacancy/".length());
            return page("vacancy-open.html").replace("100000001", number);
        }
        return page(address.getQuery().endsWith("page=0") ? "search-first-page.html" : "search-second-page.html");
    }

    private static String page(String file) throws IOException {
        return new ClassPathResource("hhru/" + file).getContentAsString(UTF_8);
    }
}
