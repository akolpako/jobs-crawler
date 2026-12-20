package io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpCalls;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpSliceTest;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.ToolCallAssert;
import io.github.akolpako.jobscrawler.application.port.in.company.QueryCompaniesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.duplicate.QueryDuplicatesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.duplicate.RelatedVacancy;
import io.github.akolpako.jobscrawler.application.port.in.place.CountSpellingsUseCase;
import io.github.akolpako.jobscrawler.application.port.in.review.Review;
import io.github.akolpako.jobscrawler.application.port.in.review.Review.ReviewFlag;
import io.github.akolpako.jobscrawler.application.port.in.review.Review.ReviewList;
import io.github.akolpako.jobscrawler.application.port.in.review.Review.ReviewRow;
import io.github.akolpako.jobscrawler.application.port.in.review.ReviewUseCase;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.DecideUseCase;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.Decision;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.OtherMarkInUse;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.QueryVacanciesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.ReasonInUse;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.TranslateUseCase;
import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.application.port.out.shared.ResultPage;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancySearch;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancySummary;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.evaluation.Band;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Mark;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Rule;
import io.github.akolpako.jobscrawler.domain.evaluation.RejectReason;
import io.github.akolpako.jobscrawler.domain.fixture.CompanyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.CvCheckFixture;
import io.github.akolpako.jobscrawler.domain.fixture.FilterResultFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import io.github.akolpako.jobscrawler.domain.vacancy.Attrs;
import io.github.akolpako.jobscrawler.domain.vacancy.DuplicateLink;
import io.github.akolpako.jobscrawler.domain.vacancy.FileRef;
import io.github.akolpako.jobscrawler.domain.vacancy.SourceRef;
import io.github.akolpako.jobscrawler.domain.vacancy.Translation;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyRefusal;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@McpSliceTest
class VacancyToolsTest {

    private static final Review.Duplicates NO_DUPLICATES =
            new Review.Duplicates("Possible duplicates", "Texts differ too much", 0.9, List.of());
    private static final Review.ReviewList NO_REJECTED =
            new Review.ReviewList("rejected", "Rejected", "Turned down lately", List.of());
    private static final String NOTE = "/Users/me/vault/CV/applys/Example/Example_Engineer.md";
    private static final FileRef CV = new FileRef(FileRef.Kind.CV, "/Users/me/vault/CV/applys/Example/cv.pdf");

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private QueryVacanciesUseCase query;

    @Autowired
    private CountSpellingsUseCase spellings;

    @Autowired
    private DecideUseCase decide;

    @Autowired
    private QueryDuplicatesUseCase duplicates;

    @Autowired
    private ReviewUseCase review;

    @Autowired
    private TranslateUseCase translate;

    @Autowired
    private QueryCompaniesUseCase companies;

    private McpCalls mcp;

    @BeforeEach
    void setUp() {
        mcp = new McpCalls(mvc);
    }

    @Test
    void search_conditions_areAppliedAndPageReturned() {
        VacancySearch search = new VacancySearch(
                Set.of(VacancyStatus.FILTERED), "jobsch", "java", Instant.parse("2026-11-15T08:00:00Z"));
        Paging paging = new Paging(1, VacancyReadTools.PAGE_SIZE);
        VacancySummary summary = new VacancySummary(
                "v1",
                "Example AG",
                "company-1",
                "Java Engineer",
                "Bern",
                List.of(),
                VacancyStatus.FILTERED,
                List.of(new SourceRef(
                        "jobsch",
                        "a1",
                        "https://example.org/a1",
                        LocalDate.of(2026, 11, 13),
                        Instant.parse("2026-11-14T08:00:00Z"))),
                new Attrs(null, null, null, null, null, "Full-time"),
                LocalDate.of(2026, 11, 13),
                null,
                null,
                List.of(FilterResultFixture.rule("language", "Fluent German required", "German required")),
                List.of(new Mark("salary", null)),
                List.of("quote_not_found"),
                null,
                false,
                null,
                null);
        given(query.search(search, paging)).willReturn(new ResultPage<>(List.of(summary), paging, 51));

        ToolCallAssert.assertThat(mcp.call(
                        "vacancies_search",
                        Map.of(
                                "filter",
                                Map.of(
                                        "status",
                                        List.of("filtered"),
                                        "source",
                                        "jobsch",
                                        "q",
                                        "java",
                                        "evaluatedSince",
                                        "2026-11-15T08:00:00Z"),
                                "page",
                                1)))
                .isJson("""

                {"items": [{"id": "v1", "company": "Example AG", "role": "Java Engineer", "city": "Bern",
                            "status": "filtered",
                            "sources": [{"source": "jobsch", "url": "https://example.org/a1",
                                         "postedAt": "2026-11-13"}],
                            "attrs": {"employmentType": "Full-time"},
                            "rules": ["language"], "marks": ["salary"], "flags": ["quote_not_found"]}],
                 "page": 1, "size": 50, "total": 51, "placesWaiting": 0,
                 "language": "de", "now": "2026-11-15T09:00:00Z"}""");
    }

    @Test
    void search_untranslated_asksForVacanciesWithoutTranslation() {
        VacancySearch search =
                new VacancySearch(Set.of(VacancyStatus.NEW), null, null, null, null, null, null, null, true);
        Paging paging = new Paging(0, VacancyReadTools.PAGE_SIZE);
        given(query.search(search, paging)).willReturn(new ResultPage<>(List.of(), paging, 0));

        ToolCallAssert.assertThat(mcp.call(
                        "vacancies_search", Map.of("filter", Map.of("status", List.of("new"), "untranslated", true))))
                .isJson("""
                        {"items": [], "page": 0, "size": 50, "total": 0, "placesWaiting": 0, "language": "de",
                         "now": "2026-11-15T09:00:00Z"}""");
    }

    @Test
    void search_nowPassedBackAsEvaluatedSince_asksForVacanciesEvaluatedFromThen() {
        given(query.search(any(), any())).willReturn(new ResultPage<>(List.of(), new Paging(0, 50), 0));
        String now = mcp.call("vacancies_search").json().get("now").asString();

        mcp.call("vacancies_search", Map.of("filter", Map.of("evaluatedSince", now)));

        verify(query)
                .search(
                        new VacancySearch(Set.of(), null, null, McpSliceTest.NOW),
                        new Paging(0, VacancyReadTools.PAGE_SIZE));
    }

    @Test
    void search_groupAndEvaluatedSince_asksForTheBandOfOneEvaluation() {
        VacancySearch search = new VacancySearch(
                Set.of(), null, null, Instant.parse("2026-11-15T08:00:00Z"), "red", null, null, null, false);
        Paging paging = new Paging(0, VacancyReadTools.PAGE_SIZE);
        given(query.search(search, paging)).willReturn(new ResultPage<>(List.of(), paging, 48));

        ToolCallAssert.assertThat(mcp.call(
                        "vacancies_search",
                        Map.of("filter", Map.of("group", "red", "evaluatedSince", "2026-11-15T08:00:00Z"))))
                .containsJson("""
                        {"total": 48}""");
    }

    @Test
    void search_unknownGroup_answersErrorWithTheGroups() {
        ToolCallAssert.assertThat(mcp.call("vacancies_search", Map.of("filter", Map.of("group", "blue"))))
                .isError("Unbekannter Wert für group: „blue“, erwartet einer von [green, yellow, red, watch, rated]");
        verifyNoInteractions(query);
    }

    @Test
    void search_spellingsWaitForTheAgent_countsThem() {
        given(query.search(any(), any())).willReturn(new ResultPage<>(List.of(), new Paging(0, 50), 0));
        given(spellings.waitingForAgent()).willReturn(7L);

        ToolCallAssert.assertThat(mcp.call("vacancies_search", Map.of("filter", Map.of("status", List.of("fetched")))))
                .containsJson("""
                        {"total": 0, "placesWaiting": 7}""");
    }

    @Test
    void get_translatedVacancy_returnsTranslation() {
        Vacancy vacancy = VacancyFixture.create()
                .rated(Band.GREEN, 1)
                .withTranslation(new Translation(
                        "de", MainLanguage.RU, "We build payment systems.", Instant.parse("2026-11-14T10:00:00Z")))
                .build();
        given(query.find("v1")).willReturn(Optional.of(vacancy));

        ToolCallAssert.assertThat(mcp.call("vacancy_get", Map.of("id", "v1"))).containsJson("""
                {"translation": {"sourceLanguage": "de", "targetLanguage": "ru", "text": "We build payment systems.",
                                 "at": "2026-11-14T10:00:00Z"}}""");
    }

    @Test
    void saveTranslation_text_isSavedForTheVacancy() {
        Vacancy translated = VacancyFixture.create()
                .rated(Band.GREEN, 1)
                .withTranslation(new Translation("de", MainLanguage.EN, "We build payment systems.", McpSliceTest.NOW))
                .build();
        given(translate.translate("v1", "de", "en", "We build payment systems."))
                .willReturn(translated);

        ToolCallAssert.assertThat(mcp.call(
                        "vacancy_save_translation",
                        Map.of(
                                "id",
                                "v1",
                                "sourceLanguage",
                                "de",
                                "targetLanguage",
                                "en",
                                "text",
                                "We build payment systems.")))
                .isJson("""
                {"id": "v1", "sourceLanguage": "de", "targetLanguage": "en", "length": 25}""");
    }

    @Test
    void saveTranslation_english_isSavedWithoutText() {
        Vacancy english = VacancyFixture.create()
                .rated(Band.GREEN, 1)
                .withTranslation(new Translation("en", MainLanguage.EN, null, McpSliceTest.NOW))
                .build();
        given(translate.translate("v1", "en", "en", null)).willReturn(english);

        ToolCallAssert.assertThat(mcp.call(
                        "vacancy_save_translation", Map.of("id", "v1", "sourceLanguage", "en", "targetLanguage", "en")))
                .isJson("""
                {"id": "v1", "sourceLanguage": "en", "targetLanguage": "en", "length": 0}""");
    }

    @Test
    void get_translationStoredBeforeTargetLanguages_answersEnglishTarget() {
        Vacancy vacancy = VacancyFixture.create()
                .rated(Band.GREEN, 1)
                .withTranslation(new Translation("en", MainLanguage.EN, null, McpSliceTest.NOW))
                .build();
        given(query.find("v1")).willReturn(Optional.of(vacancy));

        ToolCallAssert.assertThat(mcp.call("vacancy_get", Map.of("id", "v1"))).containsJson("""
                {"translation": {"sourceLanguage": "en", "targetLanguage": "en"}, "language": "de"}""");
    }

    @Test
    void saveTranslation_withoutTargetLanguage_isRefusedBySchema() {
        ToolCallAssert.assertThat(mcp.call(
                        "vacancy_save_translation",
                        Map.of("id", "v1", "sourceLanguage", "de", "text", "We build payment systems.")))
                .isError("Tool (vacancy_save_translation) input validation failed: Validation failed: JSON schema "
                        + "validation errors: [: required property 'targetLanguage' not found]");
        verifyNoInteractions(translate);
    }

    @Test
    void saveTranslation_refused_answersError() {
        given(translate.translate("v1", "de", "en", "Short."))
                .willThrow(new InvalidValueException(VacancyRefusal.TRANSLATION_TOO_SHORT.with(6, 800)));

        ToolCallAssert.assertThat(mcp.call(
                        "vacancy_save_translation",
                        Map.of("id", "v1", "sourceLanguage", "de", "targetLanguage", "en", "text", "Short.")))
                .isError(
                        "Die Übersetzung hat 6 Zeichen für einen Text von 800: übersetzen Sie den ganzen Text mit seinen Absätzen und Listen, fassen Sie ihn nicht zusammen");
    }

    @Test
    void search_unknownStatus_answersErrorWithTheStatuses() {
        ToolCallAssert.assertThat(mcp.call("vacancies_search", Map.of("filter", Map.of("status", List.of("open")))))
                .isError(
                        "Unbekannter Wert für status: „open“, erwartet einer von [discovered, title_rejected, fetched, passed, "
                                + "filtered, "
                                + "new, shortlisted, rejected, preparing, prepared, applied, closed, merged]");
        verifyNoInteractions(query);
    }

    @Test
    void search_evaluatedSinceNotAnInstant_answersError() {
        ToolCallAssert.assertThat(mcp.call("vacancies_search", Map.of("filter", Map.of("evaluatedSince", "yesterday"))))
                .isError("evaluatedSince muss ein ISO-Zeitpunkt wie 2026-11-15T08:00:00Z sein");
    }

    @Test
    void get_storedVacancy_returnsTextEvaluationAndHistory() {
        Vacancy vacancy = VacancyFixture.create()
                .filteredBy(
                        List.of(
                                FilterResultFixture.rule("employment", "Contract for 6 months"),
                                FilterResultFixture.rule("language", "German C1", "German C1")),
                        3)
                .build();
        vacancy.addDecision("Ask about the team", Instant.parse("2026-11-14T10:00:00Z"));
        given(query.find("v1")).willReturn(Optional.of(vacancy));

        ToolCallAssert.assertThat(mcp.call("vacancy_get", Map.of("id", "v1")))
                .isJson("""
                {"id": "v1", "company": "Example AG", "companyId": "company-1", "role": "Senior Software Engineer",
                 "city": "Bern", "status": "filtered",
                 "sources": [{"source": "jobsch", "url": "https://www.jobs.ch/en/vacancies/detail/a1/",
                              "postedAt": "2026-11-13"}],
                 "attrs": {},
                 "filter": {"verdict": "reject",
                            "rules": [{"criterion": "employment", "quote": "Contract for 6 months"},
                                      {"criterion": "language", "quote": "German C1", "found": "German C1"}],
                            "unconfirmed": [], "step": "filter"},
                 "marks": [], "flags": [], "criteriaVersion": 3, "evaluatedAt": "2026-11-14T09:00:00Z",
                 "decisions": [{"at": "2026-11-14T10:00:00Z", "text": "Ask about the team"}],
                 "history": [{"at": "2026-11-14T08:00:00Z", "to": "discovered", "by": "system"},
                             {"at": "2026-11-14T08:00:00Z", "from": "discovered", "to": "filtered",
                              "by": "system", "rules": ["employment", "language"]}],
                 "text": "%s", "watched": false, "group": [], "language": "de"}""".formatted(VacancyFixture.TEXT));
    }

    @Test
    void get_ratedWithFindings_returnsThemInTheRating() {
        given(query.find("v1"))
                .willReturn(
                        Optional.of(VacancyFixture.create().ratedWithFindings(3).build()));

        ToolCallAssert.assertThat(mcp.call("vacancy_get", Map.of("id", "v1"))).containsJson("""
                {"rating": {"plusFound": [{"n": 1, "words": "Staff scope"}],
                            "minusFound": [{"n": 2, "words": "Client placements"}]}}""");
    }

    @Test
    void reviewGet_rowWithFindings_givesEachRuleWhatTheTextShows() {
        ReviewRow row = new ReviewRow(
                VacancyFixture.create().ratedWithFindings(3).build(),
                null,
                List.of(new Rule(1, "Lead scope: Staff", 2)),
                List.of(new Rule(2, "Consulting", -2)),
                List.of(),
                List.of());
        given(review.review())
                .willReturn(new Review(
                        3,
                        List.of(new ReviewList("yellow", "Yellow", "Score 50 to 79", List.of(row))),
                        NO_DUPLICATES,
                        NO_REJECTED,
                        List.of(),
                        0,
                        0));

        ToolCallAssert.assertThat(mcp.call("review_get")).containsJson("""
                {"lists": [{"key": "yellow",
                            "rows": [{"plus": [{"n": 1, "text": "Lead scope: Staff", "weight": 2,
                                                "found": "Staff scope"}],
                                      "minus": [{"n": 2, "text": "Consulting", "weight": -2,
                                                 "found": "Client placements"}]}]}]}""");
    }

    @Test
    void get_vacancyInAGroup_listsTheOtherMembersWithTheirTies() {
        Vacancy primary =
                VacancyFixture.create().withId("v3").rated(Band.GREEN, 1).build();
        Vacancy merged = VacancyFixture.create().withId("v2").merged("v3").build();
        Vacancy linked = VacancyFixture.create()
                .withId("v1")
                .fetched()
                .withDuplicateOf(new DuplicateLink("v2", 0.74, DuplicateLink.Kind.DOUBTFUL))
                .build();
        given(query.find("v1")).willReturn(Optional.of(linked));
        given(duplicates.related("v1"))
                .willReturn(List.of(
                        new RelatedVacancy(primary, null),
                        new RelatedVacancy(merged, null),
                        new RelatedVacancy(linked, null)));

        ToolCallAssert.assertThat(mcp.call("vacancy_get", Map.of("id", "v1"))).containsJson("""
                {"duplicateOf": {"vacancyId": "v2", "similarity": 0.74, "kind": "doubtful"},
                 "group": [{"id": "v3", "status": "new"},
                           {"id": "v2", "status": "merged", "kind": "merged", "linkedTo": "v3"}]}""");
    }

    @Test
    void get_linkedCompanyRenamed_namesTheCompanyRecordAndTheSitesName() {
        given(query.find("v1")).willReturn(Optional.of(VacancyFixture.create().build()));
        given(companies.namesOf(Set.of("company-1"))).willReturn(Map.of("company-1", "Gelbe Post AG"));

        ToolCallAssert.assertThat(mcp.call("vacancy_get", Map.of("id", "v1"))).containsJson("""
                {"company": "Gelbe Post AG", "postedCompany": "Example AG", "companyId": "company-1"}""");
    }

    @Test
    void get_closedUnseen_answersItsReason() {
        given(query.find("v1"))
                .willReturn(Optional.of(VacancyFixture.create().closedUnseen().build()));

        ToolCallAssert.assertThat(mcp.call("vacancy_get", Map.of("id", "v1"))).containsJson("""
                {"status": "closed", "closedReason": "unseen"}""");
    }

    @Test
    void get_unknownVacancy_answersError() {
        given(query.find("nope")).willReturn(Optional.empty());

        ToolCallAssert.assertThat(mcp.call("vacancy_get", Map.of("id", "nope"))).isError("Unbekannte Stelle „nope“");
    }

    @Test
    void setStatus_rejectedWithReason_decidesForTheUserThroughTheAgent() {
        Vacancy rejected = VacancyFixture.create()
                .withRejectReason("minus_2", "Consulting")
                .decided(VacancyStatus.REJECTED)
                .build();
        given(decide.decide("v1", new Decision.Reject("minus_2"), Actor.AGENT)).willReturn(rejected);

        ToolCallAssert.assertThat(
                        mcp.call("vacancy_set_status", Map.of("id", "v1", "status", "rejected", "reason", " minus_2 ")))
                .isJson("{\"id\": \"v1\", \"status\": \"rejected\", \"rejectReason\": \"minus_2\", "
                        + "\"rejectLabel\": \"Consulting\"}");
    }

    @Test
    void setStatus_fetched_returnsAFilteredOneToTheQueue() {
        given(decide.decide(any(), any(), any()))
                .willReturn(VacancyFixture.create().fetched().build());

        mcp.call("vacancy_set_status", Map.of("id", "v1", "status", "fetched"));

        verify(decide).decide("v1", new Decision.ReturnToQueue(), Actor.AGENT);
    }

    @Test
    void setStatus_new_takesTheDecisionBack() {
        given(decide.decide(any(), any(), any()))
                .willReturn(VacancyFixture.create().rated(Band.GREEN, 1).build());

        ToolCallAssert.assertThat(mcp.call("vacancy_set_status", Map.of("id", "v1", "status", "new")))
                .containsJson("{\"status\": \"new\"}");

        verify(decide).decide("v1", new Decision.BackToReview(), Actor.AGENT);
    }

    @Test
    void setStatus_rejectedWithoutReason_answersError() {
        ToolCallAssert.assertThat(mcp.call("vacancy_set_status", Map.of("id", "v1", "status", "rejected")))
                .isError("Eine Ablehnung braucht den Grund des Nutzers");
        verifyNoInteractions(decide);
    }

    @Test
    void setStatus_statusNotForTheUser_answersError() {
        ToolCallAssert.assertThat(mcp.call("vacancy_set_status", Map.of("id", "v1", "status", "passed")))
                .isError("status muss shortlisted, rejected, applied, new oder fetched sein");
        verifyNoInteractions(decide);
    }

    @Test
    void setStatus_transitionNotAllowed_answersTheDomainError() {
        given(decide.decide(any(), any(), any()))
                .willThrow(new IllegalTransitionException(
                        VacancyRefusal.UNEXPECTED_STATUS.with("v1", "FETCHED", "[NEW]")));

        ToolCallAssert.assertThat(mcp.call("vacancy_set_status", Map.of("id", "v1", "status", "shortlisted")))
                .isError("Stelle v1 ist FETCHED, erwartet [NEW]");
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void setStatus_useCaseFails_answersInternalErrorAndLogsTheStack(CapturedOutput output) {
        given(decide.decide(any(), any(), any())).willThrow(new NullPointerException("boom"));

        ToolCallAssert.assertThat(mcp.call("vacancy_set_status", Map.of("id", "v1", "status", "shortlisted")))
                .isError("Internal error, see the server log");
        assertThat(output.getOut())
                .contains("ERROR")
                .contains("Tool vacancy_set_status failed")
                .contains("java.lang.NullPointerException: boom")
                .contains("\tat io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy.VacancyTools");
    }

    @Test
    void get_preparedWithCheck_answersThePreparationWithoutTheCheck() {
        given(query.find("v1"))
                .willReturn(Optional.of(VacancyFixture.create()
                        .decided(VacancyStatus.PREPARED)
                        .withCvCheck(CvCheckFixture.parsed().build())
                        .build()));

        ToolCallAssert.assertThat(mcp.call("vacancy_get", Map.of("id", "v1")))
                .containsJson("""
                {"status": "prepared",
                 "preparation": {"files": [{"kind": "cv", "path": "%s"}]}}""".formatted(CvCheckFixture.CV_FILE))
                .hasNothingAt("/preparation/cvCheck");
    }

    @Test
    void addDecision_note_isAddedAndAllNotesReturned() {
        Vacancy noted = VacancyFixture.create().rated(Band.GREEN, 3).build();
        noted.addDecision("Salary first", McpSliceTest.NOW);
        given(decide.addNote("v1", "Salary first")).willReturn(noted);

        ToolCallAssert.assertThat(mcp.call("vacancy_add_decision", Map.of("id", "v1", "text", "Salary first")))
                .isJson("""
                {"id": "v1", "decisions": [{"at": "2026-11-15T09:00:00Z", "text": "Salary first"}]}""");
    }

    @Test
    void reviewGet_watchedCompany_returnsItsRowWithScoreInTheWatchListOnly() {
        Company company = CompanyFixture.create()
                .withWatch()
                .withRedFlags(new Company.RedFlag("Layoffs of 10%", "https://example.org/news", YearMonth.of(2026, 9)))
                .build();
        ReviewRow row = new ReviewRow(
                VacancyFixture.create().rated(Band.GREEN, 3).build(),
                company,
                List.of(new Rule(1, "Lead scope: Staff", 2)),
                List.of(),
                List.of(new ReviewFlag("already_applied", "Already applied to this company", true)),
                company.redFlags());
        given(review.review())
                .willReturn(new Review(
                        3,
                        List.of(
                                new ReviewList("green", "Green", "Score 80 to 100", List.of()),
                                new ReviewList("watch", "Watch list", "Companies on the watch list", List.of(row))),
                        NO_DUPLICATES,
                        NO_REJECTED,
                        List.of(),
                        2,
                        7));
        given(decide.rejectReasons())
                .willReturn(List.of(
                        new ReasonInUse(new RejectReason("minus_2", "Consulting"), 3),
                        new ReasonInUse(RejectReason.other(), 0)));
        given(decide.otherMarks()).willReturn(List.of(new OtherMarkInUse("Start date unclear", 3)));

        ToolCallAssert.assertThat(mcp.call("review_get")).isJson("""
                {"criteriaVersion": 3,
                 "lists": [
                   {"key": "green", "name": "Green", "rule": "Score 80 to 100", "count": 0, "rows": []},
                   {"key": "watch", "name": "Watch list", "rule": "Companies on the watch list", "count": 1,
                    "rows": [{"id": "v1", "role": "Senior Software Engineer", "company": "Example Post AG",
                              "companyId": "company-1", "city": "Bern", "postedAt": "2026-11-13",
                              "sources": [{"source": "jobsch",
                                           "url": "https://www.jobs.ch/en/vacancies/detail/a1/",
                                           "postedAt": "2026-11-13"}],
                              "attrs": {}, "group": "green", "score": 85, "breakdown": "+2 Lead scope = 2, 85/100",
                              "plus": [{"n": 1, "text": "Lead scope: Staff", "weight": 2}], "minus": [],
                              "flags": [{"key": "already_applied", "label": "Already applied to this company",
                                         "system": true}],
                              "summary": "Lead scope.",
                              "redFlags": [{"fact": "Layoffs of 10%", "source": "https://example.org/news",
                                            "date": "2026-09"}],
                              "watched": false, "companyWatched": true}]}],
                 "duplicates": {"threshold": 0.9, "pairs": []},
                 "lastCollects": [],
                 "applications": {"thisMonth": 2, "total": 7},
                 "rejectReasons": [{"key": "minus_2", "label": "Consulting", "recent": 3},
                                   {"key": "other", "label": "Other", "recent": 0}],
                 "otherMarks": [{"text": "Start date unclear", "recent": 3}],
                 "language": "de"}""");
    }
}
