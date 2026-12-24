package io.github.akolpako.jobscrawler.adapter.in.mcp.evaluation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpCalls;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpSliceTest;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.ToolCallAssert;
import io.github.akolpako.jobscrawler.adapter.out.model.Schemas;
import io.github.akolpako.jobscrawler.application.port.in.company.QueryCompaniesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.Batch;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluateUseCase;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.EvaluationStage;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.FilterSubmission;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.ManageCriteriaUseCase;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.RatingSubmission;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.Submitted;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.UnknownBatchException;
import io.github.akolpako.jobscrawler.application.port.in.evaluation.VerdictsRefusedException;
import io.github.akolpako.jobscrawler.application.port.in.place.PlaceAnswer;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingAnswer;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingBatch;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingOutcome;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingTask;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.evaluation.Band;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Mark;
import io.github.akolpako.jobscrawler.domain.evaluation.CriteriaVersion;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterResult.Verdict;
import io.github.akolpako.jobscrawler.domain.evaluation.FilterVerdict;
import io.github.akolpako.jobscrawler.domain.evaluation.Finding;
import io.github.akolpako.jobscrawler.domain.evaluation.MinusQuote;
import io.github.akolpako.jobscrawler.domain.evaluation.Rating;
import io.github.akolpako.jobscrawler.domain.evaluation.RatingRejection;
import io.github.akolpako.jobscrawler.domain.evaluation.RatingVerdict;
import io.github.akolpako.jobscrawler.domain.evaluation.RuleBreach;
import io.github.akolpako.jobscrawler.domain.evaluation.Score;
import io.github.akolpako.jobscrawler.domain.fixture.CompanyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CriteriaFixture;
import io.github.akolpako.jobscrawler.domain.fixture.FilterResultFixture;
import io.github.akolpako.jobscrawler.domain.fixture.LocatedVacanciesFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceAliasFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceCandidateFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.place.PlaceStep;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import io.github.akolpako.jobscrawler.domain.vacancy.Translation;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@McpSliceTest
class EvaluationToolsTest {

    private static final String WHAT_TO_SEND =
            "Zum Ablehnen verdict \"reject\" senden und reject mit dem Schlüssel der verletzten harten Regel als"
                    + " criterion und einem wörtlichen quote, plus und minus [] und ohne summary. Zum Bewerten verdict"
                    + " \"rate\" ohne reject senden, mit plus, minus und summary. Eine Ablehnung steht nie in summary";

    private static final CriteriaVersion CRITERIA = new CriteriaVersion(
            3, Instant.parse("2026-11-10T08:00:00Z"), CriteriaFixture.create().build());
    private static final Instant LEASED_UNTIL = McpSliceTest.NOW.plusSeconds(1800);
    private static final String SCHEMA_REFUSAL_WITHOUT_VACANCY_ID =
            "Tool (evaluation_submit_filter) input validation failed: Validation failed: JSON schema validation "
                    + "errors: [/verdicts/0: required property 'vacancyId' not found]";
    private static final String SCHEMA_REFUSAL_WITHOUT_RATINGS =
            "Tool (evaluation_submit_rating) input validation failed: Validation failed: JSON schema validation "
                    + "errors: [: required property 'ratings' not found]";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private EvaluateUseCase evaluate;

    @Autowired
    private ManageCriteriaUseCase criteria;

    @Autowired
    private EvaluationTools tools;

    @Autowired
    private QueryCompaniesUseCase companies;

    private static final RuleBreach EMPLOYMENT = FilterResultFixture.rule("employment", "Contract for 6 months");
    private static final RuleBreach LANGUAGE = FilterResultFixture.rule("language", "German C1");

    private McpCalls mcp;

    private McpCalls.ToolCall submitRating(String json) {
        return mcp.call(
                "evaluation_submit_rating",
                JsonMapper.shared().readValue(json, new TypeReference<Map<String, ?>>() {}));
    }

    @BeforeEach
    void setUp() {
        mcp = new McpCalls(mvc);
    }

    @Test
    void nextBatch_filterStage_returnsTextsAndHardRules() {
        Batch batch = new Batch(
                "b1",
                EvaluationStage.FILTER,
                LEASED_UNTIL,
                CRITERIA,
                List.of(VacancyFixture.create().fetched().build()),
                List.of(),
                SpellingBatch.NONE,
                Map.of());
        given(evaluate.nextBatch(EvaluationStage.FILTER, 5, null)).willReturn(Optional.of(batch));

        ToolCallAssert.assertThat(mcp.call("evaluation_next_batch", Map.of("stage", "filter", "size", 5)))
                .containsJson("""
                {"batchId": "b1", "stage": "filter", "leasedUntil": "2026-11-15T09:30:00Z",
                 "criteria": {"version": 3,
                              "hardRules": [{"key": "role", "label": "Role"}, {"key": "level"},
                                            {"key": "language", "fail": "German or French B2+ required",
                                             "unclear": "German or French text, no language requirement"},
                                            {"key": "office", "unclear": "Office days not stated"},
                                            {"key": "client"}],
                              "notes": ""},
                 "vacancies": [{"id": "v1", "company": "Example AG", "companyId": "company-1",
                                "role": "Senior Software Engineer", "city": "Bern", "postedAt": "2026-11-13",
                                "marks": [], "text": "%s"}],
                 "companies": [], "language": "de"}""".formatted(VacancyFixture.TEXT));
        assertThat(mcp.call("evaluation_next_batch", Map.of("stage", "filter", "size", 5))
                        .json()
                        .get("criteria")
                        .has("plus"))
                .isFalse();
    }

    @Test
    void nextBatch_companyRenamed_namesTheCompanyRecord() {
        Batch batch = new Batch(
                "b1",
                EvaluationStage.FILTER,
                LEASED_UNTIL,
                CRITERIA,
                List.of(VacancyFixture.create().fetched().build()),
                List.of(),
                SpellingBatch.NONE,
                Map.of());
        given(evaluate.nextBatch(EvaluationStage.FILTER, 5, null)).willReturn(Optional.of(batch));
        given(companies.namesOf(Set.of("company-1"))).willReturn(Map.of("company-1", "Gelbe Post AG"));

        ToolCallAssert.assertThat(mcp.call("evaluation_next_batch", Map.of("stage", "filter", "size", 5)))
                .containsJson("""
                {"vacancies": [{"id": "v1", "company": "Gelbe Post AG", "companyId": "company-1"}]}""");
    }

    @Test
    void nextBatch_vacancyCities_carryTheRecognisedPlaces() {
        Batch batch = new Batch(
                "b1",
                EvaluationStage.FILTER,
                LEASED_UNTIL,
                CRITERIA,
                LocatedVacanciesFixture.vacancies(),
                List.of(),
                SpellingBatch.NONE,
                LocatedVacanciesFixture.located());
        given(evaluate.nextBatch(EvaluationStage.FILTER, 5, null)).willReturn(Optional.of(batch));

        ToolCallAssert.assertThat(mcp.call("evaluation_next_batch", Map.of("stage", "filter", "size", 5)))
                .containsJson("""
                {"vacancies": [
                  {"id": "v-koeniz", "city": "Köniz",
                   "places": [{"country": "CH", "region": "CH-BE", "city": "Köniz"}]},
                  {"id": "v-remote", "city": "Remote", "remote": true},
                  {"id": "v-unrecognised", "city": "Atlantis"},
                  {"id": "v-no-place"}]}""")
                .hasNothingAt("/vacancies/0/remote")
                .hasNothingAt("/vacancies/1/places")
                .hasNothingAt("/vacancies/2/places")
                .hasNothingAt("/vacancies/2/remote")
                .hasNothingAt("/vacancies/3/city")
                .hasNothingAt("/vacancies/3/places")
                .hasNothingAt("/vacancies/3/remote");
    }

    @Test
    void nextBatch_noSize_asksForTen() {
        given(evaluate.nextBatch(any(), eq(EvaluationTools.DEFAULT_BATCH), isNull()))
                .willReturn(Optional.empty());

        mcp.call("evaluation_next_batch", Map.of("stage", "rating"));

        verify(evaluate).nextBatch(EvaluationStage.RATING, EvaluationTools.DEFAULT_BATCH, null);
    }

    @Test
    void nextBatch_model_passesItOn() {
        given(evaluate.nextBatch(EvaluationStage.FILTER, 10, "claude-haiku-5-5"))
                .willReturn(Optional.empty());

        mcp.call("evaluation_next_batch", Map.of("stage", "filter", "size", 10, "model", "claude-haiku-5-5"));

        verify(evaluate).nextBatch(EvaluationStage.FILTER, 10, "claude-haiku-5-5");
    }

    @Test
    void nextBatch_ratingStage_returnsWeightedRulesScoringAndCompanies() {
        Company company = CompanyFixture.create()
                .withBrief(new Company.Briefs(new Company.Brief("## Summary", LocalDate.of(2026, 7, 1)), null))
                .build();
        Batch batch = new Batch(
                "b2",
                EvaluationStage.RATING,
                LEASED_UNTIL,
                CRITERIA,
                List.of(VacancyFixture.create()
                        .passed(3)
                        .withMarks(Mark.of("office"), Mark.other("Start date unclear"))
                        .build()),
                List.of(company),
                SpellingBatch.NONE,
                Map.of());
        given(evaluate.nextBatch(EvaluationStage.RATING, 10, null)).willReturn(Optional.of(batch));

        McpCalls.ToolCall call = mcp.call("evaluation_next_batch", Map.of("stage", "rating"));

        JsonNode criteria = call.json().get("criteria");
        assertThat(criteria.get("plus")).hasSize(5);
        assertThat(criteria.get("plus").get(0).toString())
                .isEqualTo("{\"n\":1,\"text\":\"Lead, Staff or Principal scope\",\"weight\":2}");
        assertThat(criteria.get("minus")).hasSize(5);
        assertThat(criteria.get("hardRules")).hasSize(5);
        assertThat(criteria.has("flagMinus")).isFalse();
        ToolCallAssert.assertThat(call).containsJson("""
                {"stage": "rating",
                 "criteria": {"version": 3,
                              "scoring": {"lowest": -10, "highest": 9,
                                          "bands": [{"key": "green", "from": 80, "to": 100},
                                                    {"key": "yellow", "from": 50, "to": 79},
                                                    {"key": "red", "from": 0, "to": 49}]}},
                 "vacancies": [{"id": "v1", "marks": [{"key": "office"},
                                                      {"key": "other", "text": "Start date unclear"}]}],
                 "companies": [{"id": "company-1", "name": "Example Post AG", "interviewStyle": "unknown",
                                "shortBrief": {"text": "## Summary", "checkedAt": "2026-07-01", "stale": true}}]}""");
    }

    @Test
    void nextBatch_ratingStageWithStoredTranslations_marksThemWithoutText() {
        Batch batch = new Batch(
                "b2",
                EvaluationStage.RATING,
                LEASED_UNTIL,
                CRITERIA,
                List.of(
                        VacancyFixture.create()
                                .withId("v1")
                                .passed(3)
                                .withTranslation(new Translation(
                                        "de", MainLanguage.EN, "We build payment systems.", McpSliceTest.NOW))
                                .build(),
                        VacancyFixture.create()
                                .withId("v2")
                                .passed(3)
                                .withTranslation(new Translation("en", MainLanguage.EN, null, McpSliceTest.NOW))
                                .build(),
                        VacancyFixture.create().withId("v3").passed(3).build()),
                List.of(),
                SpellingBatch.NONE,
                Map.of());
        given(evaluate.nextBatch(EvaluationStage.RATING, 10, null)).willReturn(Optional.of(batch));

        McpCalls.ToolCall call = mcp.call("evaluation_next_batch", Map.of("stage", "rating"));

        ToolCallAssert.assertThat(call).containsJson("""
                {"vacancies": [{"id": "v1", "translation": {"sourceLanguage": "de", "targetLanguage": "en"}},
                               {"id": "v2", "translation": {"sourceLanguage": "en", "targetLanguage": "en"}},
                               {"id": "v3"}],
                 "language": "de"}""");
        assertThat(call.json().get("vacancies"))
                .extracting(vacancy -> Set.copyOf(vacancy.path("translation").propertyNames()))
                .containsExactly(
                        Set.of("sourceLanguage", "targetLanguage"),
                        Set.of("sourceLanguage", "targetLanguage"),
                        Set.of());
    }

    @Test
    void nextBatch_emptyQueue_saysTheStageIsDone() {
        given(evaluate.nextBatch(EvaluationStage.FILTER, 10, null)).willReturn(Optional.empty());

        McpCalls.ToolCall call = mcp.call("evaluation_next_batch", Map.of("stage", "filter"));

        assertThat(call.error()).isFalse();
        assertThat(call.text()).isEqualTo("No vacancy waits for the filter stage.");
    }

    @Test
    void nextBatch_unknownStage_answersErrorWithTheStages() {
        ToolCallAssert.assertThat(mcp.call("evaluation_next_batch", Map.of("stage", "rate")))
                .isError("Unbekannter Wert für stage: „rate“, erwartet einer von [filter, rating]");
        verify(evaluate, never()).nextBatch(any(), any(int.class), any());
    }

    @Test
    void submitFilter_verdicts_areSubmittedAndAnswered() {
        given(evaluate.submitFilter(eq("b1"), anyList(), anyList(), anySet()))
                .willReturn(new Submitted(
                        List.of(VacancyFixture.create()
                                .filteredBy("language", "German C1", 3)
                                .build()),
                        List.of("v2"),
                        1));

        ToolCallAssert.assertThat(mcp.call(
                        "evaluation_submit_filter",
                        Map.of(
                                "batchId",
                                "b1",
                                "verdicts",
                                List.of(
                                        Map.of(
                                                "vacancyId",
                                                "v1",
                                                "role",
                                                "Java Engineer",
                                                "verdict",
                                                "reject",
                                                "rules",
                                                List.of(Map.of("criterion", "language", "quote", "German C1"))),
                                        Map.of(
                                                "vacancyId",
                                                "v2",
                                                "role",
                                                "Platform Lead",
                                                "verdict",
                                                "pass",
                                                "marks",
                                                List.of("office"),
                                                "other",
                                                "Start date unclear")))))
                .isJson("""
                        {"accepted": [{"id": "v1", "status": "filtered",
                                       "filter": {"verdict": "reject", "step": "filter", "unconfirmed": [],
                                                  "rules": [{"criterion": "language", "quote": "German C1"}]},
                                       "plus": [], "minus": [], "marks": [], "flags": [], "quotesNotFound": []}],
                         "skipped": ["v2"], "pending": 1, "places": [], "unanswered": []}""");

        verify(evaluate)
                .submitFilter(
                        eq("b1"),
                        eq(List.of(
                                new FilterSubmission(
                                        "v1",
                                        "Java Engineer",
                                        new FilterVerdict(
                                                Verdict.REJECT,
                                                List.of(FilterResultFixture.rule("language", "German C1")),
                                                List.of())),
                                new FilterSubmission(
                                        "v2",
                                        "Platform Lead",
                                        new FilterVerdict(
                                                Verdict.PASS,
                                                List.of(),
                                                List.of(Mark.of("office"), Mark.other("Start date unclear")))))),
                        eq(List.of()),
                        eq(Set.of()));
    }

    @Test
    void submitFilter_ruleWithFound_isSubmittedAndAnsweredWithIt() {
        given(evaluate.submitFilter(eq("b1"), anyList(), anyList(), anySet()))
                .willReturn(new Submitted(
                        List.of(VacancyFixture.create()
                                .filteredBy(List.of(FilterResultFixture.rule("language", "German C1", "German C1")), 3)
                                .build()),
                        List.of(),
                        0));

        ToolCallAssert.assertThat(mcp.call(
                        "evaluation_submit_filter",
                        Map.of(
                                "batchId",
                                "b1",
                                "verdicts",
                                List.of(Map.of(
                                        "vacancyId",
                                        "v1",
                                        "role",
                                        "Java Engineer",
                                        "verdict",
                                        "reject",
                                        "rules",
                                        List.of(Map.of(
                                                "criterion",
                                                "language",
                                                "quote",
                                                "German C1",
                                                "found",
                                                "German C1")))))))
                .containsJson("""
                        {"accepted": [{"filter": {"rules": [{"criterion": "language", "quote": "German C1",
                                                             "found": "German C1"}]}}]}""");

        verify(evaluate)
                .submitFilter(
                        eq("b1"),
                        eq(List.of(new FilterSubmission(
                                "v1",
                                "Java Engineer",
                                new FilterVerdict(
                                        Verdict.REJECT,
                                        List.of(FilterResultFixture.rule("language", "German C1", "German C1")),
                                        List.of())))),
                        eq(List.of()),
                        eq(Set.of()));
    }

    @Test
    void nextBatch_filterWithPlaces_returnsSpellingsAndKnownPlaces() {
        Place switzerland = PlaceFixture.country().build();
        SpellingTask cham = new SpellingTask(
                PlaceAliasFixture.create()
                        .withRaw("Cham")
                        .leased("b1", LEASED_UNTIL)
                        .build(),
                2,
                VacancyFixture.create().withCity("Cham").passed(3).build(),
                List.of(
                        PlaceCandidateFixture.town()
                                .withName("Cham")
                                .withRegion("CH-ZG", "Zug")
                                .withPopulation(17000L)
                                .build(),
                        PlaceCandidateFixture.region().stored("place-ch-ag").build()));
        SpellingTask zug = new SpellingTask(
                PlaceAliasFixture.create().withRaw("Zug").build(),
                1,
                VacancyFixture.create().withCity("Zug").passed(3).build(),
                List.of());
        Batch batch = new Batch(
                "b1",
                EvaluationStage.FILTER,
                LEASED_UNTIL,
                CRITERIA,
                List.of(),
                List.of(),
                new SpellingBatch(List.of(cham, zug), List.of(switzerland)),
                Map.of());
        given(evaluate.nextBatch(EvaluationStage.FILTER, 10, null)).willReturn(Optional.of(batch));

        ToolCallAssert.assertThat(mcp.call("evaluation_next_batch", Map.of("stage", "filter")))
                .containsJson("""
                {"batchId": "b1", "vacancies": [],
                 "places": [{"key": "cham", "raw": "Cham", "vacancies": 2,
                             "example": {"id": "v1", "role": "Senior Software Engineer", "company": "Example AG",
                                         "source": "jobsch", "city": "Cham"},
                             "candidates": [{"name": "Cham", "region": "Zug", "country": "CH", "population": 17000,
                                             "path": [{"kind": "country", "code": "CH"},
                                                      {"kind": "region", "code": "CH-ZG", "name": "Zug"},
                                                      {"kind": "city", "name": "Cham"}]},
                                            {"name": "Aargau", "country": "CH", "path": [{"id": "place-ch-ag"}]}]},
                            {"key": "zug", "raw": "Zug", "vacancies": 1,
                             "example": {"id": "v1", "role": "Senior Software Engineer", "company": "Example AG",
                                         "source": "jobsch", "city": "Zug"}}],
                 "knownPlaces": [{"id": "place-ch", "kind": "country", "name": "Switzerland", "code": "CH"}]}""");
    }

    @Test
    void submitFilter_placesAlone_areSubmittedAndAnswered() {
        given(evaluate.submitFilter(eq("b1"), anyList(), anyList(), anySet()))
                .willReturn(new Submitted(
                        List.of(),
                        List.of(),
                        0,
                        List.of(
                                new SpellingOutcome.Marked(PlaceAliasFixture.create()
                                        .withRaw("Cham")
                                        .resolved("p1")
                                        .build()),
                                new SpellingOutcome.Refused(
                                        "zug", "Not a spelling of this batch, or its lease ran out")),
                        List.of("zug")));

        ToolCallAssert.assertThat(mcp.call(
                        "evaluation_submit_filter",
                        Map.of(
                                "batchId",
                                "b1",
                                "places",
                                List.of(
                                        Map.of(
                                                "key",
                                                "cham",
                                                "paths",
                                                List.of(List.of(
                                                        Map.of("kind", "country", "code", "CH"),
                                                        Map.of("kind", "city", "name", "Cham")))),
                                        Map.of("key", "zug", "unsure", true)))))
                .isJson("""
                        {"accepted": [], "skipped": [], "pending": 0,
                         "places": [{"key": "cham", "state": "resolved", "placeIds": ["p1"]},
                                    {"key": "zug", "placeIds": [],
                                     "refused": "Not a spelling of this batch, or its lease ran out"}],
                         "unanswered": ["zug"]}""");

        verify(evaluate)
                .submitFilter(
                        "b1",
                        List.of(),
                        List.of(
                                new SpellingAnswer(
                                        "cham",
                                        new PlaceAnswer.Located(
                                                List.of(List.of(PlaceStep.country("CH"), PlaceStep.city("Cham"))))),
                                new SpellingAnswer("zug", new PlaceAnswer.Unsure())),
                        Set.of());
    }

    @Test
    void submitFilter_placeAnsweredTwoWays_isRefusedWithoutCall() {
        ToolCallAssert.assertThat(mcp.call(
                        "evaluation_submit_filter",
                        Map.of(
                                "batchId",
                                "b1",
                                "places",
                                List.of(Map.of("key", "zug", "unsure", true, "remote", true)))))
                .isJson("""
                        {"accepted": [], "skipped": [], "pending": 0,
                         "places": [{"key": "zug", "placeIds": [],
                                     "refused": "Give exactly one of paths, remote, unsure or ambiguous"}],
                         "unanswered": []}""");
        verify(evaluate, never()).submitFilter(any(), anyList(), anyList(), anySet());
    }

    @Test
    void submitFilter_otherAsKeyWithoutText_answersError() {
        ToolCallAssert.assertThat(mcp.call(
                        "evaluation_submit_filter",
                        Map.of(
                                "batchId",
                                "b1",
                                "verdicts",
                                List.of(Map.of(
                                        "vacancyId",
                                        "v1",
                                        "role",
                                        "Java Engineer",
                                        "verdict",
                                        "pass",
                                        "marks",
                                        List.of("other"))))))
                .isError(
                        "Stelle v1: Die Markierung „other“ gehört in other, in eigenen Worten mit höchstens 30 Zeichen");
        verify(evaluate, never()).submitFilter(any(), anyList(), anyList(), anySet());
    }

    @Test
    void submitFilter_otherLongerThanThirty_answersError() {
        ToolCallAssert.assertThat(mcp.call(
                        "evaluation_submit_filter",
                        Map.of(
                                "batchId",
                                "b1",
                                "verdicts",
                                List.of(Map.of(
                                        "vacancyId",
                                        "v1",
                                        "role",
                                        "Java Engineer",
                                        "verdict",
                                        "pass",
                                        "other",
                                        "x".repeat(31))))))
                .isError("Stelle v1: Der Text der Markierung 'other' hat 31 Zeichen, erlaubt sind höchstens 30: „"
                        + "x".repeat(31) + "“");
        verify(evaluate, never()).submitFilter(any(), anyList(), anyList(), anySet());
    }

    @Test
    void submitFilter_twoRules_areSubmittedAndAnsweredWithBoth() {
        given(evaluate.submitFilter(eq("b1"), anyList(), anyList(), anySet()))
                .willReturn(new Submitted(
                        List.of(VacancyFixture.create()
                                .filteredBy(List.of(EMPLOYMENT, LANGUAGE), 3)
                                .build()),
                        List.of(),
                        0));

        ToolCallAssert.assertThat(mcp.call(
                        "evaluation_submit_filter",
                        Map.of(
                                "batchId",
                                "b1",
                                "verdicts",
                                List.of(Map.of(
                                        "vacancyId",
                                        "v1",
                                        "role",
                                        "Java Engineer",
                                        "verdict",
                                        "reject",
                                        "rules",
                                        List.of(
                                                Map.of("criterion", "employment", "quote", "Contract for 6 months"),
                                                Map.of("criterion", "language", "quote", "German C1")))))))
                .containsJson("""
                        {"accepted": [{"id": "v1", "status": "filtered",
                                       "filter": {"verdict": "reject", "step": "filter", "unconfirmed": [],
                                                  "rules": [{"criterion": "employment",
                                                             "quote": "Contract for 6 months"},
                                                            {"criterion": "language", "quote": "German C1"}]}}]}""");

        verify(evaluate)
                .submitFilter(
                        "b1",
                        List.of(new FilterSubmission(
                                "v1",
                                "Java Engineer",
                                new FilterVerdict(Verdict.REJECT, List.of(EMPLOYMENT, LANGUAGE), List.of()))),
                        List.of(),
                        Set.of());
    }

    static Stream<Arguments> malformedVerdicts() {
        return Stream.of(
                Arguments.of(
                        Map.of("vacancyId", "v1", "role", "Java Engineer", "verdict", "reject"),
                        "Stelle v1: Eine Ablehnung nennt in rules jede harte Regel, die nicht erfüllt ist"),
                Arguments.of(
                        Map.of("vacancyId", "v1", "role", "Java Engineer", "verdict", "reject", "rules", List.of()),
                        "Stelle v1: Eine Ablehnung nennt in rules jede harte Regel, die nicht erfüllt ist"),
                Arguments.of(
                        Map.of(
                                "vacancyId",
                                "v1",
                                "role",
                                "Java Engineer",
                                "verdict",
                                "pass",
                                "rules",
                                List.of(Map.of("criterion", "language", "quote", "German C1"))),
                        "Stelle v1: Ein Durchlass nennt keine Regel; unklare Regeln gehören in marks"),
                Arguments.of(
                        Map.of(
                                "vacancyId",
                                "v1",
                                "role",
                                "Java Engineer",
                                "verdict",
                                "reject",
                                "rules",
                                List.of(Map.of("criterion", "language"))),
                        "Stelle v1: Regel „language“ hat kein Zitat: kopieren Sie den Satz, der sie zeigt"),
                Arguments.of(
                        Map.of(
                                "vacancyId",
                                "v1",
                                "role",
                                "Java Engineer",
                                "verdict",
                                "reject",
                                "rules",
                                List.of(Map.of("criterion", "language", "quote", ""))),
                        "Stelle v1: Regel „language“ hat kein Zitat: kopieren Sie den Satz, der sie zeigt"),
                Arguments.of(
                        Map.of(
                                "vacancyId",
                                "v1",
                                "role",
                                "Java Engineer",
                                "verdict",
                                "reject",
                                "rules",
                                List.of(
                                        Map.of("criterion", "language", "quote", "German C1"),
                                        Map.of("criterion", "language", "quote", "Deutsch"))),
                        "Stelle v1: Regel „language“ ist zweimal genannt"),
                Arguments.of(
                        Map.of(
                                "vacancyId",
                                "v1",
                                "role",
                                "Java Engineer",
                                "verdict",
                                "reject",
                                "rules",
                                List.of(Map.of("quote", "German C1"))),
                        "Stelle v1: Eine Regel in rules nennt ihre harte Regel in criterion"),
                Arguments.of(
                        Map.of(
                                "vacancyId",
                                "v1",
                                "role",
                                "Java Engineer",
                                "verdict",
                                "reject",
                                "rules",
                                Arrays.asList((Object) null)),
                        "Tool (evaluation_submit_filter) input validation failed: Validation failed: JSON schema "
                                + "validation errors: [/verdicts/1/rules/0: null found, object expected]"),
                Arguments.of(
                        Map.of(
                                "vacancyId",
                                "v1",
                                "role",
                                "Java Engineer",
                                "verdict",
                                "reject",
                                "rules",
                                List.of(ruleWithNulls())),
                        "Stelle v1: Eine Regel in rules nennt ihre harte Regel in criterion"),
                Arguments.of(
                        Map.of(
                                "vacancyId",
                                "v1",
                                "role",
                                "Java Engineer",
                                "verdict",
                                "reject",
                                "criterion",
                                "language",
                                "quote",
                                "German C1"),
                        "Stelle v1: Eine Ablehnung nennt in rules jede harte Regel, die nicht erfüllt ist"),
                Arguments.of(
                        Map.of(
                                "vacancyId",
                                "v1",
                                "role",
                                "Java Engineer",
                                "verdict",
                                "reject",
                                "rules",
                                List.of(Map.of("criterion", "language", "quote", "German C1", "found", " "))),
                        "Stelle v1: Der Befund zu Regel „language“ ist leer: nennen Sie in wenigen Wörtern, "
                                + "was die Stelle zeigt, oder lassen Sie found weg"),
                Arguments.of(
                        Map.of(
                                "vacancyId",
                                "v1",
                                "role",
                                "Java Engineer",
                                "verdict",
                                "reject",
                                "rules",
                                List.of(Map.of(
                                        "criterion",
                                        "language",
                                        "quote",
                                        "German C1",
                                        "found",
                                        "Fluent German at C1 level for the daily work with all clients"))),
                        "Stelle v1: Der Befund „Fluent German at C1 level for the daily work with all clients“ ist "
                                + "zu lang: Wörter: 12, Zeichen: 61; erlaubt sind Wörter: 3, Zeichen: 30"),
                Arguments.of(
                        Map.of("vacancyId", "v1", "verdict", "pass"),
                        "Tool (evaluation_submit_filter) input validation failed: Validation failed: JSON schema "
                                + "validation errors: [/verdicts/1: required property 'role' not found]"));
    }

    private static Map<String, @Nullable Object> ruleWithNulls() {
        Map<String, @Nullable Object> rule = new HashMap<>();
        rule.put("criterion", null);
        rule.put("quote", null);
        return rule;
    }

    @Test
    void toolsList_submitFilter_hasFieldsOfBuiltInAnswerAndBatchId() {
        JsonNode tools = mcp.request("tools/list", Map.of()).get("tools");
        JsonNode input = StreamSupport.stream(tools.spliterator(), false)
                .filter(tool -> tool.get("name").asString().equals("evaluation_submit_filter"))
                .findFirst()
                .orElseThrow()
                .get("inputSchema");

        Set<String> builtIn = Schemas.fieldsOf(Schemas.read("submit_filter"));
        builtIn.add(".batchId");
        assertThat(Schemas.fieldsOf(input)).isEqualTo(builtIn);
    }

    @Test
    void toolsList_submitRating_hasFieldsOfBuiltInAnswerAndBatchId() {
        JsonNode tools = mcp.request("tools/list", Map.of()).get("tools");
        JsonNode input = StreamSupport.stream(tools.spliterator(), false)
                .filter(tool -> tool.get("name").asString().equals("evaluation_submit_rating"))
                .findFirst()
                .orElseThrow()
                .get("inputSchema");

        Set<String> builtIn = Schemas.fieldsOf(Schemas.read("submit_rating"));
        builtIn.add(".batchId");
        assertThat(Schemas.fieldsOf(input)).isEqualTo(builtIn);
    }

    @Test
    void toolsList_filterVerdict_hasNoOneRuleForm() {
        JsonNode tools = mcp.request("tools/list", Map.of()).get("tools");
        JsonNode verdict = StreamSupport.stream(tools.spliterator(), false)
                .filter(tool -> tool.get("name").asString().equals("evaluation_submit_filter"))
                .findFirst()
                .orElseThrow()
                .get("inputSchema")
                .get("properties")
                .get("verdicts")
                .get("items");

        assertThat(verdict.get("properties").propertyNames())
                .containsExactlyInAnyOrder("vacancyId", "role", "verdict", "rules", "marks", "other");
    }

    @Test
    void toolsList_filterVerdict_requiresRole() {
        JsonNode tools = mcp.request("tools/list", Map.of()).get("tools");
        JsonNode verdict = StreamSupport.stream(tools.spliterator(), false)
                .filter(tool -> tool.get("name").asString().equals("evaluation_submit_filter"))
                .findFirst()
                .orElseThrow()
                .get("inputSchema")
                .get("properties")
                .get("verdicts")
                .get("items");

        assertThat(verdict.get("required").valueStream().map(JsonNode::asString))
                .contains("vacancyId", "role", "verdict");
    }

    @ParameterizedTest
    @MethodSource("malformedVerdicts")
    void submitFilter_malformedVerdict_answersErrorWithoutCall(Map<String, Object> verdict, String error) {
        ToolCallAssert.assertThat(mcp.call(
                        "evaluation_submit_filter",
                        Map.of(
                                "batchId",
                                "b1",
                                "verdicts",
                                List.of(
                                        Map.of("vacancyId", "v0", "role", "Java Engineer", "verdict", "pass"),
                                        verdict))))
                .isError(error);
        verify(evaluate, never()).submitFilter(any(), anyList(), anyList(), anySet());
    }

    @Test
    void submitFilter_unknownBatch_answersError() {
        given(evaluate.submitFilter(eq("gone"), anyList(), anyList(), anySet()))
                .willThrow(new UnknownBatchException("gone"));

        ToolCallAssert.assertThat(mcp.call(
                        "evaluation_submit_filter",
                        Map.of(
                                "batchId",
                                "gone",
                                "verdicts",
                                List.of(Map.of("vacancyId", "v1", "role", "Java Engineer", "verdict", "pass")))))
                .isError(
                        "Der Stapel „gone“ ist unbekannt, gehört zur anderen Stufe oder seine Reservierung ist abgelaufen: nehmen Sie einen neuen Stapel");
        verify(evaluate)
                .recordRefusal(
                        EvaluationStage.FILTER,
                        "Batch 'gone' is unknown, of the other stage or its lease ran out: take a new batch");
    }

    @Test
    void submitFilter_verdictsRefusedBesidePlaces_tellsWhatBecameOfEachAndRecordsCounts() {
        given(evaluate.submitFilter(eq("b1"), anyList(), anyList(), anySet()))
                .willThrow(new VerdictsRefusedException(
                        new UnknownBatchException("b1"),
                        true,
                        List.of(
                                new SpellingOutcome.Marked(PlaceAliasFixture.create()
                                        .withRaw("Cham")
                                        .resolved("p1")
                                        .build()),
                                new SpellingOutcome.AlreadyAnswered("baar"),
                                new SpellingOutcome.Refused("zug", "Not an ISO 3166 country code: XX"))));

        ToolCallAssert.assertThat(mcp.call(
                        "evaluation_submit_filter",
                        Map.of(
                                "batchId",
                                "b1",
                                "verdicts",
                                List.of(Map.of("vacancyId", "v1", "role", "Java Engineer", "verdict", "pass")),
                                "places",
                                List.of(
                                        Map.of("key", "cham", "unsure", true),
                                        Map.of("key", "rotkreuz", "unsure", true, "remote", true)))))
                .isError("""
                        Kein Urteil dieses Aufrufs wurde gespeichert. Der Stapel „b1“ ist unbekannt, gehört zur \
                        anderen Stufe oder seine Reservierung ist abgelaufen: nehmen Sie einen neuen Stapel
                        Gespeicherte Orte, nicht noch einmal senden: "cham", "baar"
                        Abgelehnte Orte: \n\
                        - "zug": Not an ISO 3166 country code: XX
                        - "rotkreuz": Give exactly one of paths, remote, unsure or ambiguous
                        Senden Sie für diesen Stapel keine Urteile mehr. Ein abgelehnter Ort, den der Stapel noch \
                        hält, kann in einem Aufruf ohne Urteile beantwortet werden.""");

        verify(evaluate).recordRefusal(EvaluationStage.FILTER, """
                No verdict of this call was stored. Batch 'b1' is unknown, of the other stage or its lease ran out: \
                take a new batch
                Places of the call stored: 2, refused: 2""");
    }

    @Test
    void submitFilter_ruleWithoutQuoteBesidePlaces_isRefusedBeforeAnythingIsStored() {
        ToolCallAssert.assertThat(mcp.call(
                        "evaluation_submit_filter",
                        Map.of(
                                "batchId",
                                "b1",
                                "verdicts",
                                List.of(Map.of(
                                        "vacancyId",
                                        "v1",
                                        "role",
                                        "Java Engineer",
                                        "verdict",
                                        "reject",
                                        "rules",
                                        List.of(Map.of("criterion", "language")))),
                                "places",
                                List.of(Map.of("key", "zug", "unsure", true)))))
                .isError("Stelle v1: Regel „language“ hat kein Zitat: kopieren Sie den Satz, der sie zeigt");

        verify(evaluate, never()).submitFilter(any(), anyList(), anyList(), anySet());
    }

    @Test
    void submitFilter_verdictRefusedBeforeTheCall_recordsTheRefusal() {
        mcp.call(
                "evaluation_submit_filter",
                Map.of(
                        "batchId",
                        "b1",
                        "verdicts",
                        List.of(Map.of(
                                "vacancyId",
                                "v1",
                                "role",
                                "Java Engineer",
                                "verdict",
                                "pass",
                                "marks",
                                List.of("other")))));

        verify(evaluate).recordRefusal(eq(EvaluationStage.FILTER), startsWith("Vacancy v1: "));
    }

    @Test
    void submitFilter_refusalNotRecorded_answersTheRefusal() {
        given(evaluate.submitFilter(eq("gone"), anyList(), anyList(), anySet()))
                .willThrow(new UnknownBatchException("gone"));
        willThrow(new IllegalStateException("The record of the stage is gone"))
                .given(evaluate)
                .recordRefusal(any(), any());

        ToolCallAssert.assertThat(mcp.call(
                        "evaluation_submit_filter",
                        Map.of(
                                "batchId",
                                "gone",
                                "verdicts",
                                List.of(Map.of("vacancyId", "v1", "role", "Java Engineer", "verdict", "pass")))))
                .isError(
                        "Der Stapel „gone“ ist unbekannt, gehört zur anderen Stufe oder seine Reservierung ist abgelaufen: nehmen Sie einen neuen Stapel");
    }

    @Test
    void submitFilter_verdictWithoutVacancyId_answersRefusalAndRecordsIt() {
        CallToolResult result = tools.submitFilter(
                "b1", List.of(new FilterInput(null, "Java Engineer", "pass", null, null, null)), null);

        assertThat(result.isError()).isTrue();
        assertThat(result.content())
                .singleElement()
                .isEqualTo(new TextContent(
                        "Ein Urteil hat keine vacancyId: geben Sie die id einer Stelle des Stapels an"));
        verify(evaluate)
                .recordRefusal(
                        EvaluationStage.FILTER, "A verdict has no vacancyId: give the id of a vacancy of the batch");
    }

    @Test
    void submitFilter_verdictWithoutVacancyIdRefusedBySchema_recordsTheRefusal() {
        ToolCallAssert.assertThat(mcp.call(
                        "evaluation_submit_filter",
                        Map.of(
                                "batchId",
                                "b1",
                                "verdicts",
                                List.of(Map.of("role", "Java Engineer", "verdict", "pass")))))
                .isError(SCHEMA_REFUSAL_WITHOUT_VACANCY_ID);

        verify(evaluate).recordRefusal(EvaluationStage.FILTER, SCHEMA_REFUSAL_WITHOUT_VACANCY_ID);
        verify(evaluate, never()).submitFilter(any(), anyList(), anyList(), anySet());
    }

    @Test
    void submitFilter_schemaRefusalNotRecorded_answersTheRefusal() {
        willThrow(new IllegalStateException("The record of the stage is gone"))
                .given(evaluate)
                .recordRefusal(any(), any());

        ToolCallAssert.assertThat(mcp.call(
                        "evaluation_submit_filter",
                        Map.of(
                                "batchId",
                                "b1",
                                "verdicts",
                                List.of(Map.of("role", "Java Engineer", "verdict", "pass")))))
                .isError(SCHEMA_REFUSAL_WITHOUT_VACANCY_ID);
    }

    @Test
    void submitRating_refusedBySchema_recordsNoRefusal() {
        ToolCallAssert.assertThat(mcp.call("evaluation_submit_rating", Map.of("batchId", "b2")))
                .isError(SCHEMA_REFUSAL_WITHOUT_RATINGS);

        verify(evaluate, never()).recordRefusal(any(), any());
    }

    @Test
    void submitFilter_placeAnsweredTwoWaysWithVerdict_isHandedOnAsRefused() {
        given(evaluate.submitFilter(eq("b1"), anyList(), anyList(), anySet()))
                .willReturn(new Submitted(List.of(), List.of(), 0));

        mcp.call(
                "evaluation_submit_filter",
                Map.of(
                        "batchId",
                        "b1",
                        "verdicts",
                        List.of(Map.of("vacancyId", "v1", "role", "Java Engineer", "verdict", "pass")),
                        "places",
                        List.of(Map.of("key", "zug", "unsure", true, "remote", true))));

        verify(evaluate)
                .submitFilter(
                        "b1",
                        List.of(new FilterSubmission(
                                "v1", "Java Engineer", new FilterVerdict(Verdict.PASS, List.of(), List.of()))),
                        List.of(),
                        Set.of("zug"));
    }

    @Test
    void submitFilter_accepted_recordsNoRefusal() {
        given(evaluate.submitFilter(eq("b1"), anyList(), anyList(), anySet()))
                .willReturn(new Submitted(List.of(), List.of(), 0));

        mcp.call(
                "evaluation_submit_filter",
                Map.of(
                        "batchId",
                        "b1",
                        "verdicts",
                        List.of(Map.of("vacancyId", "v1", "role", "Java Engineer", "verdict", "pass"))));

        verify(evaluate, never()).recordRefusal(any(), any());
    }

    @Test
    void submitRating_ratings_areSubmittedAndAnswerTheScore() {
        given(evaluate.submitRating(eq("b2"), anyList()))
                .willReturn(new Submitted(
                        List.of(VacancyFixture.create().rated(Band.GREEN, 3).build()), List.of(), 0));

        ToolCallAssert.assertThat(mcp.call(
                        "evaluation_submit_rating",
                        Map.of(
                                "batchId",
                                "b2",
                                "ratings",
                                List.of(Map.of(
                                        "vacancyId",
                                        "v1",
                                        "verdict",
                                        "rate",
                                        "plus",
                                        List.of(1, 2),
                                        "minus",
                                        List.of(),
                                        "summary",
                                        "Lead scope.")))))
                .isJson("""
                        {"accepted": [{"id": "v1", "status": "new", "group": "green", "score": 85,
                                       "filter": {"verdict": "pass", "rules": [], "unconfirmed": [], "step": "filter"},
                                       "plus": [1], "minus": [], "marks": [], "flags": [], "quotesNotFound": []}],
                         "skipped": [], "pending": 0, "places": [], "unanswered": []}""");

        verify(evaluate)
                .submitRating(
                        "b2",
                        List.of(new RatingSubmission(
                                "v1", new RatingVerdict(List.of(1, 2), List.of(), List.of(), "Lead scope."))));
    }

    @Test
    void submitRating_minusQuotes_areSubmittedAndMissedOnesAnswered() {
        Rating stored = new Rating(
                "yellow",
                List.of(1),
                List.of(2, 3),
                "Consultancy.",
                new Score(-2, 50),
                List.of(new MinusQuote(2, "We are a consulting firm.")),
                List.of(new MinusQuote(3, "Not in text")),
                List.of(),
                List.of());
        given(evaluate.submitRating(eq("b2"), anyList()))
                .willReturn(new Submitted(
                        List.of(VacancyFixture.create().ratedAs(stored, 3).build()), List.of(), 0));

        ToolCallAssert.assertThat(mcp.call(
                        "evaluation_submit_rating",
                        Map.of(
                                "batchId",
                                "b2",
                                "ratings",
                                List.of(Map.of(
                                        "vacancyId",
                                        "v1",
                                        "verdict",
                                        "rate",
                                        "plus",
                                        List.of(1),
                                        "minus",
                                        List.of(2, 3),
                                        "summary",
                                        "Consultancy.",
                                        "minusQuotes",
                                        List.of(
                                                Map.of("n", 2, "quote", "We are a consulting firm."),
                                                Map.of("n", 3, "quote", "Not in text")))))))
                .containsJson("""
                        {"accepted": [{"id": "v1", "minus": [2, 3], "quotesNotFound": [3]}]}""");

        verify(evaluate)
                .submitRating(
                        "b2",
                        List.of(new RatingSubmission(
                                "v1",
                                new RatingVerdict(
                                        List.of(1),
                                        List.of(2, 3),
                                        List.of(),
                                        "Consultancy.",
                                        List.of(
                                                new MinusQuote(2, "We are a consulting firm."),
                                                new MinusQuote(3, "Not in text"))))));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "",
                ", \"minusQuotes\": []",
                ", \"minusQuotes\": [{\"n\": 2, \"quote\": \"\"}, {\"n\": 3, \"quote\": \" \"}]"
            })
    void submitRating_minusesWithoutQuotes_areSubmittedWithNoQuote(String quotes) {
        given(evaluate.submitRating(eq("b2"), anyList())).willReturn(new Submitted(List.of(), List.of(), 0));

        mcp.call(
                "evaluation_submit_rating",
                JsonMapper.shared().readValue("""
                        {"batchId": "b2", "ratings": [{"vacancyId": "v1", "verdict": "rate", "plus": [1], "minus": [2, 3],
                          "summary": "Consultancy."%s}]}""".formatted(quotes), new TypeReference<Map<String, Object>>() {}));

        verify(evaluate)
                .submitRating(
                        "b2",
                        List.of(new RatingSubmission(
                                "v1",
                                new RatingVerdict(List.of(1), List.of(2, 3), List.of(), "Consultancy.", List.of()))));
    }

    @Test
    void submitRating_findings_areSubmittedWithTheVerdict() {
        given(evaluate.submitRating(eq("b2"), anyList()))
                .willReturn(new Submitted(
                        List.of(VacancyFixture.create().rated(Band.YELLOW, 3).build()), List.of(), 0));

        mcp.call(
                "evaluation_submit_rating",
                Map.of(
                        "batchId",
                        "b2",
                        "ratings",
                        List.of(Map.of(
                                "vacancyId",
                                "v1",
                                "verdict",
                                "rate",
                                "plus",
                                List.of(1),
                                "minus",
                                List.of(2),
                                "summary",
                                "Consultancy.",
                                "plusFound",
                                List.of(Map.of("n", 1, "words", "Senior with ownership")),
                                "minusFound",
                                List.of(Map.of("n", 2, "words", "Client placements"))))));

        verify(evaluate)
                .submitRating(
                        "b2",
                        List.of(new RatingSubmission(
                                "v1",
                                new RatingVerdict(
                                        List.of(1),
                                        List.of(2),
                                        List.of(),
                                        "Consultancy.",
                                        List.of(),
                                        List.of(new Finding(1, "Senior with ownership")),
                                        List.of(new Finding(2, "Client placements"))))));
    }

    @Test
    void submitRating_reject_isSubmittedAsRejection() {
        given(evaluate.submitRating(eq("b2"), anyList()))
                .willReturn(new Submitted(
                        List.of(VacancyFixture.create()
                                .filteredBy("role", "Stack: Django.", 3)
                                .build()),
                        List.of(),
                        0));

        ToolCallAssert.assertThat(mcp.call(
                        "evaluation_submit_rating",
                        Map.of(
                                "batchId",
                                "b2",
                                "ratings",
                                List.of(Map.of(
                                        "vacancyId",
                                        "v1",
                                        "verdict",
                                        "reject",
                                        "reject",
                                        Map.of("criterion", "role", "quote", "Stack: Django."))))))
                .containsJson("""
                        {"accepted": [{"id": "v1", "status": "filtered"}]}""");

        verify(evaluate)
                .submitRating("b2", List.of(new RatingSubmission("v1", new RatingRejection("role", "Stack: Django."))));
    }

    @Test
    void submitRating_rejectWithFound_isSubmittedWithIt() {
        given(evaluate.submitRating(eq("b2"), anyList()))
                .willReturn(new Submitted(
                        List.of(VacancyFixture.create()
                                .filteredBy("role", "Stack: Django.", 3)
                                .build()),
                        List.of(),
                        0));

        mcp.call(
                "evaluation_submit_rating",
                Map.of(
                        "batchId",
                        "b2",
                        "ratings",
                        List.of(Map.of(
                                "vacancyId",
                                "v1",
                                "verdict",
                                "reject",
                                "reject",
                                Map.of("criterion", "role", "quote", "Stack: Django.", "found", "Python, Django")))));

        verify(evaluate)
                .submitRating(
                        "b2",
                        List.of(new RatingSubmission(
                                "v1", new RatingRejection("role", "Stack: Django.", "Python, Django"))));
    }

    @Test
    void submitRating_blankReject_isSubmittedAsRating() {
        given(evaluate.submitRating(eq("b2"), anyList())).willReturn(new Submitted(List.of(), List.of(), 0));

        mcp.call(
                "evaluation_submit_rating",
                Map.of(
                        "batchId",
                        "b2",
                        "ratings",
                        List.of(Map.of(
                                "vacancyId",
                                "v1",
                                "verdict",
                                "rate",
                                "plus",
                                List.of(1),
                                "minus",
                                List.of(),
                                "summary",
                                "Fits",
                                "reject",
                                Map.of("criterion", "", "quote", "")))));

        verify(evaluate)
                .submitRating(
                        "b2",
                        List.of(new RatingSubmission(
                                "v1", new RatingVerdict(List.of(1), List.of(), List.of(), "Fits"))));
    }

    @Test
    void submitRating_rejectWithoutCriterion_answersWhatToDo() {
        ToolCallAssert.assertThat(mcp.call(
                        "evaluation_submit_rating",
                        Map.of(
                                "batchId",
                                "b2",
                                "ratings",
                                List.of(Map.of(
                                        "vacancyId",
                                        "v1",
                                        "verdict",
                                        "reject",
                                        "reject",
                                        Map.of("criterion", "", "quote", "Stack: Django."))))))
                .isError("Stelle v1: reject braucht in criterion den Schlüssel einer harten Regel und ein quote. "
                        + WHAT_TO_SEND);
        verify(evaluate, never()).submitRating(any(), anyList());
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = ';',
            value = {
                "\"summary\": \"Abgelehnt: Level fails\"; verdict fehlt",
                "\"verdict\": \" \", \"summary\": \"Passt\"; verdict fehlt",
                "\"verdict\": \"maybe\", \"summary\": \"Passt\"; verdict \"maybe\" ist unbekannt",
                "\"verdict\": \"reject\"; verdict ist reject, aber reject fehlt oder ist leer",
                "\"verdict\": \"reject\", \"reject\": {\"criterion\": \"\", \"quote\": \"\"}; verdict ist reject, aber reject fehlt oder ist leer",
                "\"verdict\": \"rate\", \"summary\": \"Passt\", \"reject\": {\"criterion\": \"role\", \"quote\": \"Stack: Django.\"}; verdict ist rate, aber reject ist ausgefüllt",
                "\"reject\": {\"criterion\": \"role\", \"quote\": \"Stack: Django.\"}; verdict fehlt"
            })
    void submitRating_verdictMissingOrAgainstReject_storesNothingAndSaysWhatToSend(String fields, String problem) {
        ToolCallAssert.assertThat(submitRating(
                        "{\"batchId\": \"b2\", \"ratings\": [{\"vacancyId\": \"v0\", \"verdict\": \"rate\", \"plus\": [1],"
                                + " \"minus\": [], \"summary\": \"Passt\"}, {\"vacancyId\": \"v1\", \"plus\": [],"
                                + " \"minus\": [], " + fields + "}]}"))
                .isError("Stelle v1: " + problem + ". " + WHAT_TO_SEND);
        verify(evaluate, never()).submitRating(any(), anyList());
    }

    @Test
    void submitRating_withoutVerdictAndSummary_answersBothTheVerdictFirst() {
        ToolCallAssert.assertThat(submitRating("""
                                {"batchId": "b2", "ratings": [{"vacancyId": "v1", "plus": [], "minus": []}]}"""))
                .isError("Stelle v1: Fehler der Bewertung: 2; alle in einem Aufruf korrigieren: (1) verdict fehlt. "
                        + WHAT_TO_SEND + "; (2) summary fehlt oder ist leer; eine Bewertung braucht eine Zeile dazu,"
                        + " was der Job ist und warum er passt oder nicht");
        verify(evaluate, never()).submitRating(any(), anyList());
    }

    @Test
    void submitRating_ratingWithNothingMarked_isSubmittedAsRating() {
        given(evaluate.submitRating(eq("b2"), anyList())).willReturn(new Submitted(List.of(), List.of(), 0));

        submitRating("""
                {"batchId": "b2", "ratings": [{"vacancyId": "v1", "verdict": "rate", "plus": [], "minus": [],
                  "summary": "Nichts trifft zu"}]}""");

        verify(evaluate)
                .submitRating(
                        "b2",
                        List.of(new RatingSubmission(
                                "v1", new RatingVerdict(List.of(), List.of(), List.of(), "Nichts trifft zu"))));
    }

    @Test
    void submitRating_ratingWithoutSummary_answersError() {
        ToolCallAssert.assertThat(mcp.call(
                        "evaluation_submit_rating",
                        Map.of(
                                "batchId",
                                "b2",
                                "ratings",
                                List.of(Map.of(
                                        "vacancyId",
                                        "v1",
                                        "verdict",
                                        "rate",
                                        "plus",
                                        List.of(1),
                                        "minus",
                                        List.of())))))
                .isError("Stelle v1: summary fehlt oder ist leer; eine Bewertung braucht eine Zeile dazu, was der Job"
                        + " ist und warum er passt oder nicht");
        verify(evaluate, never()).submitRating(any(), anyList());
    }

    @Test
    void submitRating_emptySummaryAndUnmarkedMinus_answersBothTheSummaryFirst() {
        ToolCallAssert.assertThat(mcp.call(
                        "evaluation_submit_rating",
                        JsonMapper.shared().readValue("""
                                {"batchId": "b2", "ratings": [{"vacancyId": "v1", "verdict": "rate", "plus": [1], "minus": [],
                                  "summary": "", "minusFound": [{"n": 3, "words": "Agentur"}]}]}""", new TypeReference<Map<String, Object>>() {})))
                .isError("Stelle v1: Fehler der Bewertung: 2; alle in einem Aufruf korrigieren: (1) summary fehlt oder"
                        + " ist leer; eine Bewertung braucht eine Zeile dazu, was der Job ist und warum er passt oder"
                        + " nicht; (2) Ein Befund zu Minus 3, das die Bewertung nicht markiert: geben Sie Befunde nur"
                        + " zu den Minuspunkten in minus");
        verify(evaluate, never()).submitRating(any(), anyList());
    }

    @Test
    void submitRating_withoutSummaryPlusAndMinus_answersBoth() {
        ToolCallAssert.assertThat(mcp.call(
                        "evaluation_submit_rating",
                        Map.of("batchId", "b2", "ratings", List.of(Map.of("vacancyId", "v1", "verdict", "rate")))))
                .isError("Stelle v1: Fehler der Bewertung: 2; alle in einem Aufruf korrigieren: (1) summary fehlt oder"
                        + " ist leer; eine Bewertung braucht eine Zeile dazu, was der Job ist und warum er passt oder"
                        + " nicht; (2) eine Bewertung braucht plus und minus, die Nummern der zutreffenden Regeln, []"
                        + " wenn keine zutrifft");
        verify(evaluate, never()).submitRating(any(), anyList());
    }

    @Test
    void submitRating_summaryInAnotherLanguageThanTheUsers_storesNothingAndNamesIt() {
        ToolCallAssert.assertThat(mcp.call(
                        "evaluation_submit_rating",
                        Map.of(
                                "batchId",
                                "b2",
                                "ratings",
                                List.of(
                                        Map.of(
                                                "vacancyId",
                                                "v1",
                                                "verdict",
                                                "rate",
                                                "plus",
                                                List.of(1),
                                                "minus",
                                                List.of(),
                                                "summary",
                                                "Führungsrolle mit Verantwortung für die Architektur."),
                                        Map.of(
                                                "vacancyId",
                                                "v2",
                                                "verdict",
                                                "rate",
                                                "plus",
                                                List.of(1),
                                                "minus",
                                                List.of(),
                                                "summary",
                                                "Lead role with ownership of the architecture and the platform.")))))
                .isError("Nichts wurde gespeichert: summary von v2 ist nicht auf Deutsch, der Sprache des Nutzers, "
                        + "geschrieben. Auf Deutsch schreiben und alle Bewertungen des Aufrufs erneut einreichen; "
                        + "Zitate bleiben, wie sie sind");
        verify(evaluate, never()).submitRating(any(), anyList());
    }

    @ParameterizedTest
    @ValueSource(strings = {"placeholder", " N/A. ", "-"})
    void submitRating_ratingWithFillerSummary_answersError(String summary) {
        ToolCallAssert.assertThat(mcp.call(
                        "evaluation_submit_rating",
                        Map.of(
                                "batchId",
                                "b2",
                                "ratings",
                                List.of(Map.of(
                                        "vacancyId",
                                        "v1",
                                        "verdict",
                                        "rate",
                                        "plus",
                                        List.of(1),
                                        "minus",
                                        List.of(),
                                        "summary",
                                        summary)))))
                .isError("Stelle v1: summary ist nur ein Platzhalter; eine Bewertung braucht eine Zeile dazu, was der "
                        + "Job ist und warum er passt oder nicht");
        verify(evaluate, never()).submitRating(any(), anyList());
    }

    @ParameterizedTest
    @ValueSource(strings = {"plus", "minus"})
    void submitRating_ratingWithoutPlusOrMinus_answersWhatToGive(String given) {
        ToolCallAssert.assertThat(mcp.call(
                        "evaluation_submit_rating",
                        Map.of(
                                "batchId",
                                "b2",
                                "ratings",
                                List.of(Map.of(
                                        "vacancyId", "v1", "verdict", "rate", "summary", "Fits", given, List.of(1))))))
                .isError(
                        "Stelle v1: eine Bewertung braucht plus und minus, die Nummern der zutreffenden Regeln, [] wenn "
                                + "keine zutrifft");
        verify(evaluate, never()).submitRating(any(), anyList());
    }

    @Test
    void criteriaGet_activeVersion_returnsAllRules() {
        given(criteria.active()).willReturn(Optional.of(CRITERIA));

        McpCalls.ToolCall call = mcp.call("criteria_get");

        ToolCallAssert.assertThat(call).containsJson("""
                {"version": 3, "createdAt": "2026-11-10T08:00:00Z",
                 "scoring": {"lowest": -10, "highest": 9}, "notes": ""}""");
        JsonNode json = call.json();
        assertThat(json.get("hardRules")).hasSize(5);
        assertThat(json.get("hardRules").get(3).toString())
                .isEqualTo(
                        "{\"key\":\"office\",\"label\":\"Office\",\"unclear\":\"Office days not stated\",\"countries\":[]}");
        assertThat(json.get("plus")).hasSize(5);
        assertThat(json.get("minus")).hasSize(5);
    }

    @Test
    void criteriaGet_noCriteria_answersError() {
        given(criteria.active()).willReturn(Optional.empty());

        ToolCallAssert.assertThat(mcp.call("criteria_get"))
                .isError("Die Kriterien fehlen: laden Sie zuerst ein Preset mit Kriterien oder speichern Sie sie");
    }
}
