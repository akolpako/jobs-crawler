package io.github.akolpako.jobscrawler.adapter.out.mongo;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.EmbeddedMongoConfiguration;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoCompanyRepository;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoCriteriaRepository;
import io.github.akolpako.jobscrawler.adapter.out.mongo.repository.MongoSettingsRepository;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluateUseCase;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationStage;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.evaluation.Band;
import io.github.akolpako.jobscrawler.domain.fixture.CompanyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CriteriaFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;
import java.util.stream.IntStream;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@SpringBootTest
@AutoConfigureMockMvc
@Import(EmbeddedMongoConfiguration.class)
class ResponseTimeIntegrationTest {

    private static final Duration REVIEW_LIMIT = Duration.ofMillis(200);
    private static final Duration DIGEST_LIMIT = Duration.ofMillis(300);
    private static final Duration BATCH_LIMIT = Duration.ofMillis(500);
    private static final int COMPANIES = 400;
    private static final Instant YEAR_AGO = Instant.parse("2025-11-22T06:00:00Z");
    private static final String FOUR_KB_TEXT = "We build payment systems in Java and Spring. ".repeat(90);
    private static final int ATTEMPTS = 5;
    private static final int BATCH = 10;
    private static final String MODEL = "test-model";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private MongoOperations mongo;

    @Autowired
    private MongoCompanyRepository companies;

    @Autowired
    private MongoCriteriaRepository criteria;

    @Autowired
    private MongoSettingsRepository settings;

    @Autowired
    private EvaluateUseCase evaluate;

    @BeforeEach
    void storeAYearOfVacancies() {
        settings.save(SettingsFixture.create().build());
        criteria.insert(CriteriaFixture.create().firstVersion(YEAR_AGO));
        IntStream.range(0, COMPANIES)
                .forEach(n -> companies.insert(CompanyFixture.create()
                        .unsaved()
                        .withName("Company " + n)
                        .build()));
        List<VacancyDocument> documents = new ArrayList<>();
        add(documents, 5_000, n -> VacancyFixture.create().titleRejected("junior"));
        add(
                documents,
                2_500,
                n -> VacancyFixture.create().withText(FOUR_KB_TEXT).filteredBy("language", "German C1", 1));
        add(
                documents,
                1_200,
                n -> VacancyFixture.create()
                        .withText(FOUR_KB_TEXT)
                        .decided(VacancyStatus.REJECTED)
                        .withRejectReason("minus_1", "Consulting"));
        add(documents, 400, n -> VacancyFixture.create().withText(FOUR_KB_TEXT).decided(VacancyStatus.CLOSED));
        add(documents, 300, n -> VacancyFixture.create().withText(FOUR_KB_TEXT).rated(Band.values()[n % 3], 1));
        add(documents, 250, n -> VacancyFixture.create().withText(FOUR_KB_TEXT).fetched());
        add(documents, 150, n -> VacancyFixture.create().withText(FOUR_KB_TEXT).passed(1));
        add(documents, 100, n -> VacancyFixture.create().discovered());
        add(documents, 100, n -> VacancyFixture.create().withText(FOUR_KB_TEXT).decided(VacancyStatus.APPLIED));
        mongo.insert(documents, VacancyDocument.COLLECTION);
    }

    private void add(List<VacancyDocument> documents, int count, IntFunction<VacancyFixture> fixture) {
        List<String> companyIds = companies.findAll().stream().map(Company::id).toList();
        IntStream.range(0, count).forEach(n -> {
            String id = new ObjectId().toHexString();
            int at = documents.size();
            Instant discovered = YEAR_AGO.plus(Duration.ofMinutes(at * 52L));
            documents.add(VacancyDocument.from(
                    fixture.apply(n)
                            .withIdAndSource(id)
                            .withCompany(companyIds.get(at % companyIds.size()), "Company " + at % companyIds.size())
                            .withDiscoveredAt(discovered)
                            .withPostedAt(LocalDate.ofInstant(discovered, ZoneOffset.UTC))
                            .build(),
                    id));
        });
    }

    @Test
    void review_tenThousandVacancies_answersInTime() {
        Duration took = medianOf(() -> mvc.get().uri("/api/review").exchange());

        assertThat(mvc.get().uri("/api/review").exchange()).hasStatusOk();
        assertThat(took).isLessThan(REVIEW_LIMIT);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/pipeline", "/api/stats"})
    void digest_tenThousandVacancies_answersInTime(String uri) {
        Duration took = medianOf(() -> mvc.get().uri(uri).exchange());

        assertThat(mvc.get().uri(uri).exchange()).hasStatusOk();
        assertThat(took).isLessThan(DIGEST_LIMIT);
    }

    @ParameterizedTest
    @EnumSource(EvaluationStage.class)
    void nextBatch_tenThousandVacancies_answersInTime(EvaluationStage stage) {
        Duration took = medianOf(() -> evaluate.nextBatch(stage, BATCH, MODEL));

        assertThat(evaluate.nextBatch(stage, BATCH, MODEL)).isPresent();
        assertThat(took).isLessThan(BATCH_LIMIT);
    }

    private static Duration medianOf(Runnable call) {
        call.run();
        long[] nanos = IntStream.range(0, ATTEMPTS)
                .mapToLong(attempt -> {
                    long start = System.nanoTime();
                    call.run();
                    return System.nanoTime() - start;
                })
                .sorted()
                .toArray();
        return Duration.ofNanos(nanos[ATTEMPTS / 2]);
    }
}
