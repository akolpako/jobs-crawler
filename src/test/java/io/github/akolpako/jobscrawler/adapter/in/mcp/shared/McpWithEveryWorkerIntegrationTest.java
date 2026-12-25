package io.github.akolpako.jobscrawler.adapter.in.mcp.shared;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.EmbeddedMongoConfiguration;
import io.github.akolpako.jobscrawler.application.fake.StoredVacancies;
import io.github.akolpako.jobscrawler.application.port.out.cv.CvRepository;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.CriteriaRepository;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelSettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.domain.fixture.AiSettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CriteriaFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CvFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CvRecommendationFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.model.StageWorker;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@SpringBootTest
@AutoConfigureMockMvc
@Import(EmbeddedMongoConfiguration.class)
class McpWithEveryWorkerIntegrationTest {

    private static final String AGENT_MODEL = "claude-opus-5-5";
    private static final Instant SAVED_AT = Instant.parse("2026-11-14T08:00:00Z");

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private ModelSettingsRepository settings;

    @Autowired
    private CriteriaRepository criteria;

    @Autowired
    private VacancyRepository vacancies;

    @Autowired
    private CvRepository cvs;

    private McpCalls mcp;

    @BeforeEach
    void setUp() {
        mcp = new McpCalls(mvc);
        criteria.insert(CriteriaFixture.create().firstVersion(SAVED_AT));
        cvs.save(CvFixture.create().build());
    }

    @ParameterizedTest
    @CsvSource({"API, API", "API, AGENT", "AGENT, API", "AGENT, AGENT"})
    void evaluationTools_everySwitch_filterAndRate(StageWorker evaluate, StageWorker prepare) {
        switched(evaluate, prepare);
        String id = StoredVacancies.store(vacancies, VacancyFixture.create().fetched())
                .id();

        ToolCallAssert.assertThat(mcp.call(
                        "evaluation_submit_filter",
                        Map.of(
                                "batchId",
                                leased("filter"),
                                "verdicts",
                                List.of(Map.of(
                                        "vacancyId",
                                        id,
                                        "role",
                                        VacancyFixture.ROLE,
                                        "verdict",
                                        "pass",
                                        "rules",
                                        List.of())))))
                .containsJson("""
                        {"accepted": [{"status": "passed"}]}""");
        ToolCallAssert.assertThat(mcp.call(
                        "evaluation_submit_rating",
                        Map.of(
                                "batchId",
                                leased("rating"),
                                "ratings",
                                List.of(Map.of(
                                        "vacancyId",
                                        id,
                                        "verdict",
                                        "rate",
                                        "plus",
                                        List.of(1),
                                        "minus",
                                        List.of(),
                                        "summary",
                                        "A backend role in a payments team that fits the profile")))))
                .containsJson("""
                        {"accepted": [{"status": "new"}]}""");
    }

    @ParameterizedTest
    @CsvSource({"API, API", "API, AGENT", "AGENT, API", "AGENT, AGENT"})
    void cvTools_everySwitch_readAndStoreAdvice(StageWorker evaluate, StageWorker prepare) {
        switched(evaluate, prepare);
        String id = StoredVacancies.store(vacancies, VacancyFixture.create().decided(VacancyStatus.SHORTLISTED))
                .id();

        assertThat(List.of(
                        mcp.call("cv_get"),
                        mcp.call("cv_guide", Map.of("kind", "review")),
                        mcp.call("cv_guide", Map.of("kind", "fit")),
                        mcp.call("cv_fit_get", Map.of("vacancyId", id))))
                .noneMatch(McpCalls.ToolCall::error);
        ToolCallAssert.assertThat(mcp.call(
                        "cv_submit_review",
                        Map.of(
                                "model",
                                AGENT_MODEL,
                                "recommendations",
                                List.of(Map.of(
                                        "area", "headline",
                                        "priority", "high",
                                        "cvQuote", CvRecommendationFixture.QUOTE,
                                        "problem", "The headline names no skill",
                                        "suggestion", "Name your main skill next to your role")))))
                .containsJson("""
                        {"by": "agent"}""");
        ToolCallAssert.assertThat(mcp.call(
                        "cv_submit_fit",
                        Map.of(
                                "vacancyId",
                                id,
                                "model",
                                AGENT_MODEL,
                                "keywords",
                                List.of(),
                                "recommendations",
                                List.of())))
                .containsJson("""
                        {"by": "agent"}""");
    }

    private void switched(StageWorker evaluate, StageWorker prepare) {
        settings.save(AiSettingsFixture.create().withWorkers(evaluate, prepare).build());
    }

    private String leased(String stage) {
        return mcp.call("evaluation_next_batch", Map.of("stage", stage, "size", 1))
                .json()
                .get("batchId")
                .asString();
    }
}
