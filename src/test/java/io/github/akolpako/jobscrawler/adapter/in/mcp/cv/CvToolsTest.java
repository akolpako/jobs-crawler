package io.github.akolpako.jobscrawler.adapter.in.mcp.cv;

import static io.github.akolpako.jobscrawler.application.fake.StoredVacancies.store;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.when;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpCalls;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpSliceTest;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.ToolCallAssert;
import io.github.akolpako.jobscrawler.adapter.out.model.Schemas;
import io.github.akolpako.jobscrawler.application.cv.CvAdviceStores;
import io.github.akolpako.jobscrawler.application.cv.CvAgentAdviceService;
import io.github.akolpako.jobscrawler.application.cv.CvGuides;
import io.github.akolpako.jobscrawler.application.fake.FakeCvFitRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeCvRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeVacancyRepository;
import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.application.port.in.cv.AdviceProgress;
import io.github.akolpako.jobscrawler.application.port.in.cv.AdviseCvUseCase;
import io.github.akolpako.jobscrawler.application.port.in.cv.CheckCvUseCase;
import io.github.akolpako.jobscrawler.application.port.in.cv.CvFit;
import io.github.akolpako.jobscrawler.application.port.in.cv.CvFitView;
import io.github.akolpako.jobscrawler.application.port.in.cv.CvGuideKind;
import io.github.akolpako.jobscrawler.application.port.in.cv.CvReviewView;
import io.github.akolpako.jobscrawler.application.port.in.cv.ReviewedCv;
import io.github.akolpako.jobscrawler.application.port.in.cv.WriteCvAdviceUseCase;
import io.github.akolpako.jobscrawler.domain.cv.ContactPlace;
import io.github.akolpako.jobscrawler.domain.cv.Cv;
import io.github.akolpako.jobscrawler.domain.cv.CvFinding;
import io.github.akolpako.jobscrawler.domain.cv.advice.AdviceAuthor;
import io.github.akolpako.jobscrawler.domain.cv.advice.CvReview;
import io.github.akolpako.jobscrawler.domain.fixture.CvFitAdviceFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CvFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CvRecommendationFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CvReviewFixture;
import io.github.akolpako.jobscrawler.domain.fixture.FitKeywordFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import tools.jackson.databind.JsonNode;

@McpSliceTest
class CvToolsTest {

    private static final String MODEL = "claude-opus-5-5";
    private static final String KOTLIN_TEXT = "We build payment systems. Experience with Kotlin is a must.";
    private static final String NOT_IN_CV = "Lead Architect at Made Up Corp";
    private static final Cv CV = CvFixture.create().build();

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private CheckCvUseCase checks;

    @Autowired
    private AdviseCvUseCase advice;

    @Autowired
    private WriteCvAdviceUseCase writing;

    private final FakeCvRepository records = new FakeCvRepository();
    private final FakeCvFitRepository fits = new FakeCvFitRepository();
    private final FakeVacancyRepository vacancies = new FakeVacancyRepository();
    private final CvAgentAdviceService server = new CvAgentAdviceService(
            new CvAdviceStores(records, fits, vacancies, new FakeSettingsRepository()),
            new CvGuides(),
            new MutableClock(McpSliceTest.NOW));

    private McpCalls mcp;

    @BeforeEach
    void setUp() {
        mcp = new McpCalls(mvc);
    }

    private void reviewCheckedByTheServer() {
        records.save(CV);
        when(writing.submitReview(anyString(), anyList()))
                .thenAnswer(call -> server.submitReview(call.getArgument(0), call.getArgument(1)));
    }

    private Vacancy fitCheckedByTheServer() {
        records.save(CV);
        Vacancy vacancy =
                store(vacancies, VacancyFixture.create().withText(KOTLIN_TEXT).decided(VacancyStatus.SHORTLISTED));
        when(writing.submitFit(anyString(), anyString(), anyList(), anyList()))
                .thenAnswer(call -> server.submitFit(
                        call.getArgument(0), call.getArgument(1), call.getArgument(2), call.getArgument(3)));
        return vacancy;
    }

    private JsonNode inputSchemaOf(String tool) {
        JsonNode tools = mcp.request("tools/list", Map.of()).get("tools");
        return StreamSupport.stream(tools.spliterator(), false)
                .filter(listed -> listed.get("name").asString().equals(tool))
                .findFirst()
                .orElseThrow()
                .get("inputSchema");
    }

    private static Map<String, String> recommendation(String cvQuote) {
        return Map.of(
                "area", "headline",
                "priority", "high",
                "cvQuote", cvQuote,
                "problem", "The headline names no skill",
                "suggestion", "Name your main skill next to your role");
    }

    @Test
    void get_uploadedCv_givesTextFindingsAndStoredRecommendations() {
        Cv reviewed = CvFixture.create()
                .withReview(CvReviewFixture.create().byAgent().build())
                .build();
        when(checks.findings(reviewed))
                .thenReturn(List.of(
                        new CvFinding.Contacts(ContactPlace.BODY, ContactPlace.HEADER_ONLY, ContactPlace.MISSING)));
        when(writing.mainLanguage()).thenReturn(MainLanguage.DE);
        when(advice.reviewed())
                .thenReturn(Optional.of(new ReviewedCv(
                        reviewed, new CvReviewView(new AdviceProgress.Idle(), reviewed.review(), null, null))));

        ToolCallAssert.assertThat(mcp.call("cv_get")).containsJson("""
                        {"fileName": "alex-example-cv.pdf", "format": "pdf", "pages": 1, "cvLanguage": "en", "mainLanguage": "de",
                         "text": "Alex Example\\nSenior Java Engineer at Example Systems AG\\n",
                         "findings": [{"key": "contacts", "severity": "warn",
                                       "values": {"email": "body", "phone": "header_only", "linkedin": "missing"}}],
                         "reviewRunning": false,
                         "review": {"by": "agent", "model": "claude-sonnet-5-5",
                                    "recommendations": [{"area": "headline", "priority": "high",
                                                         "cvQuote": "Senior Java Engineer at Example Systems AG"}]}}
                        """);
    }

    @Test
    void get_noCv_tellsToAddItInTheInterface() {
        when(advice.reviewed()).thenReturn(Optional.empty());

        ToolCallAssert.assertThat(mcp.call("cv_get"))
                .isText("No CV is uploaded: ask the user to add one on the Prepare screen of the interface.");
    }

    @Test
    void guide_fit_returnsTheGuide() {
        when(writing.guide(CvGuideKind.FIT)).thenReturn("# How to fit the CV");

        ToolCallAssert.assertThat(mcp.call("cv_guide", Map.of("kind", "fit"))).isText("# How to fit the CV");
    }

    @Test
    void guide_unknownKind_isRefused() {
        ToolCallAssert.assertThat(mcp.call("cv_guide", Map.of("kind", "letter")))
                .isError("Unbekannter Wert für kind: „letter“, erwartet einer von [review, fit]");
    }

    @Test
    void submitReview_quoteNotInCv_isRefusedWithTheItemAndItsReason() {
        reviewCheckedByTheServer();

        ToolCallAssert.assertThat(mcp.call(
                        "cv_submit_review",
                        Map.of(
                                "model",
                                MODEL,
                                "recommendations",
                                List.of(recommendation(CvRecommendationFixture.QUOTE), recommendation(NOT_IN_CV)))))
                .isError("Der Server hat die Empfehlungen abgelehnt, keine ist gespeichert; korrigieren Sie sie und "
                        + "senden Sie alle erneut: recommendation 2: the CV quote is not in the CV");
    }

    @Test
    void submitReview_checked_isStoredByTheAgent() {
        reviewCheckedByTheServer();

        ToolCallAssert.assertThat(mcp.call(
                        "cv_submit_review",
                        Map.of(
                                "model",
                                MODEL,
                                "recommendations",
                                List.of(recommendation(CvRecommendationFixture.QUOTE)))))
                .containsJson("""
                        {"by": "agent", "model": "claude-opus-5-5", "at": "2026-11-15T09:00:00Z",
                         "recommendations": [{"area": "headline", "priority": "high",
                                              "cvQuote": "Senior Java Engineer at Example Systems AG",
                                              "problem": "The headline names no skill",
                                              "suggestion": "Name your main skill next to your role"}]}
                        """);
        assertThat(records.find().orElseThrow().review())
                .extracting(CvReview::by, CvReview::model)
                .containsExactly(AdviceAuthor.AGENT, MODEL);
    }

    @Test
    void submitReview_unknownArea_isRefused() {
        ToolCallAssert.assertThat(mcp.call(
                        "cv_submit_review",
                        Map.of(
                                "model",
                                MODEL,
                                "recommendations",
                                List.of(Map.of(
                                        "area", "photo",
                                        "priority", "high",
                                        "cvQuote", "",
                                        "problem", "No photo",
                                        "suggestion", "Add one")))))
                .isError("Unbekannter Wert für area: „photo“, erwartet einer von [headline, summary, experience, "
                        + "skills, education, layout, language, other]");
    }

    @Test
    void submitReview_noCv_isRefusedPlainly() {
        when(writing.submitReview(eq(MODEL), anyList()))
                .thenAnswer(call -> server.submitReview(call.getArgument(0), call.getArgument(1)));

        ToolCallAssert.assertThat(mcp.call("cv_submit_review", Map.of("model", MODEL, "recommendations", List.of())))
                .isError("Kein Lebenslauf hochgeladen");
    }

    @Test
    void submitFit_vacancyQuoteNotInVacancy_isRefusedWithTheItemAndItsReason() {
        Vacancy vacancy = fitCheckedByTheServer();

        ToolCallAssert.assertThat(mcp.call(
                        "cv_submit_fit",
                        Map.of(
                                "vacancyId",
                                vacancy.id(),
                                "model",
                                MODEL,
                                "keywords",
                                List.of(Map.of(
                                        "term", "Scala",
                                        "alsoAs", List.of(),
                                        "importance", "required",
                                        "vacancyQuote", "Experience with Scala")),
                                "recommendations",
                                List.of())))
                .isError("Der Server hat die Empfehlungen abgelehnt, keine ist gespeichert; korrigieren Sie sie und "
                        + "senden Sie alle erneut: keyword 1: the vacancy quote is not in the vacancy");
    }

    @Test
    void submitFit_checked_isStoredByTheAgent() {
        Vacancy vacancy = fitCheckedByTheServer();

        ToolCallAssert.assertThat(mcp.call(
                        "cv_submit_fit",
                        Map.of(
                                "vacancyId",
                                vacancy.id(),
                                "model",
                                MODEL,
                                "keywords",
                                List.of(Map.of(
                                        "term",
                                        "Kotlin",
                                        "alsoAs",
                                        List.of("Kotlin/JVM"),
                                        "importance",
                                        "required",
                                        "vacancyQuote",
                                        FitKeywordFixture.QUOTE)),
                                "recommendations",
                                List.of(Map.of(
                                        "kind", "add_if_true",
                                        "priority", "medium",
                                        "vacancyQuote", FitKeywordFixture.QUOTE,
                                        "cvQuote", "",
                                        "suggestion", "If you used Kotlin, name it")))))
                .containsJson("""
                        {"by": "agent", "model": "claude-opus-5-5",
                         "keywords": [{"term": "Kotlin", "importance": "required"}],
                         "recommendations": [{"kind": "add_if_true", "cvQuote": ""}]}
                        """);
        assertThat(fits.find(vacancy.id()).orElseThrow().by()).isEqualTo(AdviceAuthor.AGENT);
    }

    @Test
    void submitFit_vacancyNotInPrepare_isRefused() {
        records.save(CV);
        Vacancy applied = store(vacancies, VacancyFixture.create().decided(VacancyStatus.APPLIED));
        when(writing.submitFit(eq(applied.id()), eq(MODEL), anyList(), anyList()))
                .thenAnswer(call -> server.submitFit(
                        call.getArgument(0), call.getArgument(1), call.getArgument(2), call.getArgument(3)));

        ToolCallAssert.assertThat(mcp.call(
                        "cv_submit_fit",
                        Map.of(
                                "vacancyId", applied.id(),
                                "model", MODEL,
                                "keywords", List.of(),
                                "recommendations", List.of())))
                .isError("Empfehlungen für eine Stelle gibt es nur unter „Vorbereiten“; Status: Beworben");
    }

    @Test
    void fitGet_storedAdvice_givesFindingsAndRecommendations() {
        when(writing.mainLanguage()).thenReturn(MainLanguage.DE);
        when(checks.fit("vacancy-1"))
                .thenReturn(new CvFit(true, true, List.of(new CvFinding.Headline(false, "Java Engineer"))));
        when(advice.fit("vacancy-1"))
                .thenReturn(Optional.of(new CvFitView(
                        new AdviceProgress.Running("run-3"),
                        CvFitAdviceFixture.create().byAgent().build(),
                        null,
                        null)));

        ToolCallAssert.assertThat(mcp.call("cv_fit_get", Map.of("vacancyId", "vacancy-1")))
                .containsJson("""
                        {"vacancyId": "vacancy-1", "mainLanguage": "de",
                         "findings": [{"key": "headline", "severity": "info", "values": {"named": false, "role": "Java Engineer"}}],
                         "fitRunning": true,
                         "fit": {"by": "agent", "keywords": [{"term": "Kotlin"}]}}
                        """);
    }

    @Test
    void fitGet_readsAdviceBeforeChecks() {
        when(writing.mainLanguage()).thenReturn(MainLanguage.DE);
        when(advice.fit("vacancy-1"))
                .thenReturn(Optional.of(new CvFitView(new AdviceProgress.Idle(), null, null, null)));
        when(checks.fit("vacancy-1")).thenReturn(new CvFit(true, true, List.of()));

        mcp.call("cv_fit_get", Map.of("vacancyId", "vacancy-1"));

        InOrder reads = inOrder(advice, checks);
        reads.verify(advice).fit("vacancy-1");
        reads.verify(checks).fit("vacancy-1");
    }

    @Test
    void fitGet_noCv_isRefusedPlainly() {
        when(checks.fit("vacancy-1")).thenReturn(new CvFit(false, false, List.of()));
        when(advice.fit("vacancy-1")).thenReturn(Optional.empty());

        ToolCallAssert.assertThat(mcp.call("cv_fit_get", Map.of("vacancyId", "vacancy-1")))
                .isError("Kein Lebenslauf hochgeladen");
    }

    @Test
    void toolsList_submitReview_hasFieldsOfBuiltInAnswerAndModel() {
        Set<String> builtIn = Schemas.fieldsOf(Schemas.read("submit_cv_review"));
        builtIn.add(".model");

        JsonNode input = inputSchemaOf("cv_submit_review");

        assertThat(Schemas.fieldsOf(input)).isEqualTo(builtIn);
    }

    @Test
    void toolsList_submitFit_hasFieldsOfBuiltInAnswerModelAndVacancyId() {
        Set<String> builtIn = Schemas.fieldsOf(Schemas.read("submit_cv_fit"));
        builtIn.add(".model");
        builtIn.add(".vacancyId");

        JsonNode input = inputSchemaOf("cv_submit_fit");

        assertThat(Schemas.fieldsOf(input)).isEqualTo(builtIn);
    }

    @Test
    void toolsList_submitReview_requiresWhatTheBuiltInAnswerRequires() {
        JsonNode item = inputSchemaOf("cv_submit_review")
                .get("properties")
                .get("recommendations")
                .get("items");

        assertThat(item.get("required").valueStream().map(JsonNode::asString))
                .containsExactlyInAnyOrder("area", "priority", "cvQuote", "problem", "suggestion");
    }
}
