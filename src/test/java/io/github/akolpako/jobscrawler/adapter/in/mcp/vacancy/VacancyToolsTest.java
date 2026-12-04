package io.github.akolpako.jobscrawler.adapter.in.mcp.vacancy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpCalls;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpSliceTest;
import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.ToolCallAssert;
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
import io.github.akolpako.jobscrawler.application.port.in.vacancy.PreparationUpdate;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.QueryVacanciesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.ReasonInUse;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.TranslateUseCase;
import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.application.port.out.shared.ResultPage;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancySearch;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancySummary;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.evaluation.Band;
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
import io.github.akolpako.jobscrawler.domain.vacancy.CvCheck;
import io.github.akolpako.jobscrawler.domain.vacancy.DuplicateLink;
import io.github.akolpako.jobscrawler.domain.vacancy.FileRef;
import io.github.akolpako.jobscrawler.domain.vacancy.Preparation;
import io.github.akolpako.jobscrawler.domain.vacancy.SourceRef;
import io.github.akolpako.jobscrawler.domain.vacancy.Translation;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyRefusal;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import tools.jackson.databind.JsonNode;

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
                new Attrs(null, null, null, null, "Full-time"),
                LocalDate.of(2026, 11, 13),
                null,
                null,
                List.of("language"),
                null,
                false,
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
                            "attrs": {"employmentType": "Full-time"}}],
                 "page": 1, "size": 50, "total": 51, "placesWaiting": 0,
                 "language": "de"}""");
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
                        {"items": [], "page": 0, "size": 50, "total": 0, "placesWaiting": 0, "language": "de"}""");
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
                                FilterResultFixture.rule("language", "German C1")),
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
                                      {"criterion": "language", "quote": "German C1"}],
                            "unconfirmed": [], "step": "filter"},
                 "marks": [], "flags": [], "criteriaVersion": 3, "evaluatedAt": "2026-11-14T09:00:00Z",
                 "decisions": [{"at": "2026-11-14T10:00:00Z", "text": "Ask about the team"}],
                 "history": [{"at": "2026-11-14T08:00:00Z", "to": "discovered", "by": "system"},
                             {"at": "2026-11-14T08:00:00Z", "from": "discovered", "to": "filtered",
                              "by": "system", "rules": ["employment", "language"]}],
                 "text": "%s", "watched": false, "group": [], "language": "de"}""".formatted(VacancyFixture.TEXT));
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
    void setPreparation_preparingWithPaths_passesThemOn() {
        Vacancy preparing = VacancyFixture.create()
                .decided(VacancyStatus.PREPARING)
                .withPreparation(new Preparation(McpSliceTest.NOW, NOTE, List.of(CV)))
                .build();
        given(decide.prepare(any(), any(), any())).willReturn(preparing);

        ToolCallAssert.assertThat(mcp.call(
                        "vacancy_set_preparation",
                        Map.of(
                                "id",
                                "v1",
                                "status",
                                "preparing",
                                "notePath",
                                NOTE,
                                "files",
                                List.of(Map.of("kind", "cv", "path", CV.path())))))
                .isJson("""
                        {"id": "v1", "status": "preparing",
                         "preparation": {"startedAt": "2026-11-15T09:00:00Z", "notePath": "%s",
                                         "files": [{"kind": "cv", "path": "%s"}]}}""".formatted(NOTE, CV.path()));
        verify(decide).prepare("v1", new PreparationUpdate(VacancyStatus.PREPARING, NOTE, List.of(CV)), Actor.AGENT);
    }

    @Test
    void setPreparation_preparedWithoutPaths_keepsStored() {
        given(decide.prepare(any(), any(), any()))
                .willReturn(VacancyFixture.create()
                        .decided(VacancyStatus.PREPARED)
                        .withPreparation(new Preparation(McpSliceTest.NOW, NOTE, List.of()))
                        .build());

        mcp.call("vacancy_set_preparation", Map.of("id", "v1", "status", "prepared"));

        verify(decide).prepare("v1", new PreparationUpdate(VacancyStatus.PREPARED, null, List.of()), Actor.AGENT);
    }

    @Test
    void setPreparation_resumeMatcherCheck_passesItOnAndAnswersItWithoutScore() {
        given(decide.prepare(any(), any(), any()))
                .willReturn(VacancyFixture.create()
                        .decided(VacancyStatus.PREPARED)
                        .withCvCheck(CvCheckFixture.parsed()
                                .withCheckedAt(McpSliceTest.NOW)
                                .build())
                        .build());

        ToolCallAssert.assertThat(mcp.call(
                        "vacancy_set_preparation",
                        Map.of(
                                "id",
                                "v1",
                                "status",
                                "prepared",
                                "files",
                                List.of(Map.of("kind", "cv", "path", CvCheckFixture.CV_FILE)),
                                "cvCheck",
                                Map.of(
                                        "method",
                                        "resume_matcher",
                                        "file",
                                        CvCheckFixture.CV_FILE,
                                        "extractability",
                                        "full",
                                        "parseIssues",
                                        List.of("The photo is skipped."),
                                        "gaps",
                                        List.of("Kafka Streams", "Terraform")))))
                .isJson("""
                        {"id": "v1", "status": "prepared",
                         "preparation": {"startedAt": "2026-11-14T08:00:00Z",
                                         "files": [{"kind": "cv", "path": "%1$s"}],
                                         "cvCheck": {"method": "resume_matcher", "file": "%1$s",
                                                     "checkedAt": "2026-11-15T09:00:00Z", "extractability": "full",
                                                     "parseIssues": ["The photo is skipped."],
                                                     "gaps": ["Kafka Streams", "Terraform"]}}}""".formatted(CvCheckFixture.CV_FILE));
        verify(decide)
                .prepare(
                        "v1",
                        new PreparationUpdate(
                                VacancyStatus.PREPARED,
                                null,
                                List.of(CvCheckFixture.CV),
                                CvCheckFixture.parsed().result()),
                        Actor.AGENT);
    }

    @Test
    void setPreparation_keywordsCheck_passesWordsOnly() {
        given(decide.prepare(any(), any(), any()))
                .willReturn(VacancyFixture.create()
                        .decided(VacancyStatus.PREPARING)
                        .withCvCheck(CvCheckFixture.wordsOnly().build())
                        .build());

        mcp.call(
                "vacancy_set_preparation",
                Map.of(
                        "id",
                        "v1",
                        "status",
                        "preparing",
                        "cvCheck",
                        Map.of(
                                "method",
                                "keywords",
                                "file",
                                CvCheckFixture.CV_FILE,
                                "gaps",
                                List.of("Kotlin", "Azure"))));

        verify(decide)
                .prepare(
                        "v1",
                        new PreparationUpdate(
                                VacancyStatus.PREPARING,
                                null,
                                List.of(),
                                CvCheckFixture.wordsOnly().result()),
                        Actor.AGENT);
    }

    @Test
    void setPreparation_withoutCheck_passesNoneAndAnswersTheStoredOne() {
        given(decide.prepare(any(), any(), any()))
                .willReturn(VacancyFixture.create()
                        .decided(VacancyStatus.PREPARING)
                        .withCvCheck(CvCheckFixture.wordsOnly().build())
                        .build());

        ToolCallAssert.assertThat(mcp.call(
                        "vacancy_set_preparation", Map.of("id", "v1", "status", "preparing", "notePath", NOTE)))
                .containsJson("""
                        {"preparation": {"cvCheck": {"method": "keywords", "file": "%s",
                                                     "checkedAt": "2026-11-14T10:00:00Z", "parseIssues": [],
                                                     "gaps": ["Kotlin", "Azure"]}}}""".formatted(CvCheckFixture.CV_FILE));
        verify(decide)
                .prepare("v1", new PreparationUpdate(VacancyStatus.PREPARING, NOTE, List.of(), null), Actor.AGENT);
    }

    @Test
    void setPreparation_filesWithoutTheCheckedCv_answersWithoutCheck() {
        given(decide.prepare(any(), any(), any()))
                .willReturn(VacancyFixture.create()
                        .decided(VacancyStatus.PREPARING)
                        .withPreparation(new Preparation(McpSliceTest.NOW, null, List.of(CV)))
                        .build());

        ToolCallAssert.assertThat(mcp.call(
                        "vacancy_set_preparation",
                        Map.of(
                                "id",
                                "v1",
                                "status",
                                "preparing",
                                "files",
                                List.of(Map.of("kind", "cv", "path", CV.path())))))
                .isJson("""
                        {"id": "v1", "status": "preparing",
                         "preparation": {"startedAt": "2026-11-15T09:00:00Z",
                                         "files": [{"kind": "cv", "path": "%s"}]}}""".formatted(CV.path()));
    }

    @Test
    void setPreparation_checkOfAFileNotAmongTheCvFiles_answersTheRefusal() {
        given(decide.prepare(any(), any(), any()))
                .willThrow(
                        new InvalidValueException(VacancyRefusal.CV_FILE_UNKNOWN.with("/cv/old.pdf", "[/cv/new.pdf]")));

        ToolCallAssert.assertThat(mcp.call(
                        "vacancy_set_preparation",
                        Map.of(
                                "id",
                                "v1",
                                "status",
                                "preparing",
                                "cvCheck",
                                Map.of("method", "keywords", "file", "/cv/old.pdf"))))
                .isError("cvCheck.file /cv/old.pdf ist keine CV-Datei der Vorbereitung; CV-Dateien: [/cv/new.pdf]");
    }

    static Stream<Arguments> wrongChecks() {
        return Stream.of(
                Arguments.of(
                        Map.of("method", "ats", "file", "/cv/CV.pdf"),
                        "Unbekannter Wert für cvCheck.method: „ats“, erwartet einer von [resume_matcher, keywords]"),
                Arguments.of(
                        Map.of("method", "resume_matcher", "file", "/cv/CV.pdf", "extractability", "most"),
                        "Unbekannter Wert für cvCheck.extractability: „most“, erwartet einer von [full, partial, none]"),
                Arguments.of(
                        Map.of("method", "resume_matcher", "file", "/cv/CV.pdf"),
                        "cvCheck mit resume_matcher braucht extractability"),
                Arguments.of(
                        Map.of("method", "keywords", "file", "/cv/CV.pdf", "extractability", "full"),
                        "cvCheck mit keywords liest nichts aus: lassen Sie extractability und parseIssues weg"),
                Arguments.of(
                        Map.of("method", "keywords", "file", "/cv/CV.pdf", "parseIssues", List.of("Photo")),
                        "cvCheck mit keywords liest nichts aus: lassen Sie extractability und parseIssues weg"),
                Arguments.of(Map.of("method", "keywords", "file", " "), "cvCheck.file darf nicht leer sein"),
                Arguments.of(
                        Map.of("method", "keywords", "file", "/cv/CV.pdf", "gaps", List.of(" ")),
                        "Ein Eintrag in cvCheck.gaps darf nicht leer sein"),
                Arguments.of(
                        Map.of("method", "keywords", "file", "/cv/CV.pdf", "gaps", List.of("x".repeat(41))),
                        "Eintrag „" + "x".repeat(41) + "“ in cvCheck.gaps ist länger als 40 Zeichen"),
                Arguments.of(
                        Map.of(
                                "method",
                                "keywords",
                                "file",
                                "/cv/CV.pdf",
                                "gaps",
                                IntStream.rangeClosed(1, 31)
                                        .mapToObj(i -> "word" + i)
                                        .toList()),
                        "cvCheck.gaps enthält 31 Wörter, höchstens 30"),
                Arguments.of(
                        Map.of(
                                "method",
                                "resume_matcher",
                                "file",
                                "/cv/CV.pdf",
                                "extractability",
                                "full",
                                "parseIssues",
                                List.of("")),
                        "Ein Eintrag in cvCheck.parseIssues darf nicht leer sein"),
                Arguments.of(
                        Map.of(
                                "method",
                                "resume_matcher",
                                "file",
                                "/cv/CV.pdf",
                                "extractability",
                                "full",
                                "parseIssues",
                                List.of("y".repeat(121))),
                        "Eintrag „" + "y".repeat(121) + "“ in cvCheck.parseIssues ist länger als 120 Zeichen"),
                Arguments.of(
                        Map.of(
                                "method",
                                "resume_matcher",
                                "file",
                                "/cv/CV.pdf",
                                "extractability",
                                "full",
                                "parseIssues",
                                Collections.nCopies(11, "The photo is skipped.")),
                        "cvCheck.parseIssues enthält 11 Zeilen, höchstens 10"));
    }

    @ParameterizedTest
    @MethodSource("wrongChecks")
    void setPreparation_wrongCheck_answersErrorAndPassesNothing(Map<String, Object> check, String message) {
        ToolCallAssert.assertThat(mcp.call(
                        "vacancy_set_preparation",
                        Map.of(
                                "id",
                                "v1",
                                "status",
                                "preparing",
                                "files",
                                List.of(Map.of("kind", "cv", "path", "/cv/CV.pdf")),
                                "cvCheck",
                                check)))
                .isError(message);
        verifyNoInteractions(decide);
    }

    @Test
    void toolsList_cvCheck_takesNoOtherFieldThanItsOwn() {
        JsonNode tools = mcp.request("tools/list", Map.of()).get("tools");
        JsonNode cvCheck = StreamSupport.stream(tools.spliterator(), false)
                .filter(tool -> tool.get("name").asString().equals("vacancy_set_preparation"))
                .findFirst()
                .orElseThrow()
                .get("inputSchema")
                .get("properties")
                .get("cvCheck");

        assertThat(cvCheck.get("additionalProperties").asBoolean(true)).isFalse();
        assertThat(cvCheck.get("properties").propertyNames())
                .containsExactlyInAnyOrder("method", "file", "extractability", "parseIssues", "gaps");
        assertThat(cvCheck.get("required").toString()).isEqualTo("[\"file\",\"method\"]");
    }

    @Test
    void get_preparedWithCheck_answersTheCheck() {
        given(query.find("v1"))
                .willReturn(Optional.of(VacancyFixture.create()
                        .decided(VacancyStatus.PREPARED)
                        .withCvCheck(CvCheckFixture.parsed()
                                .withExtractability(CvCheck.Extractability.NONE)
                                .withParseIssues(List.of("No text layer: the pages are images."))
                                .withGaps(List.of())
                                .build())
                        .build()));

        ToolCallAssert.assertThat(mcp.call("vacancy_get", Map.of("id", "v1")))
                .containsJson("""
                {"status": "prepared",
                 "preparation": {"cvCheck": {"method": "resume_matcher", "file": "%s",
                                             "checkedAt": "2026-11-14T10:00:00Z", "extractability": "none",
                                             "parseIssues": ["No text layer: the pages are images."],
                                             "gaps": []}}}""".formatted(CvCheckFixture.CV_FILE));
    }

    @Test
    void setPreparation_otherStatus_answersError() {
        ToolCallAssert.assertThat(mcp.call("vacancy_set_preparation", Map.of("id", "v1", "status", "applied")))
                .isError("Eine Vorbereitung ist preparing oder prepared, nicht APPLIED");
        verifyNoInteractions(decide);
    }

    @Test
    void setPreparation_unknownFileKind_answersError() {
        ToolCallAssert.assertThat(mcp.call(
                        "vacancy_set_preparation",
                        Map.of(
                                "id",
                                "v1",
                                "status",
                                "preparing",
                                "files",
                                List.of(Map.of("kind", "photo", "path", "/tmp/a.png")))))
                .isError("Unbekannter Wert für kind: „photo“, erwartet einer von [cv, letter, other]");
        verifyNoInteractions(decide);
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
                    "rows": [{"id": "v1", "role": "Senior Software Engineer", "company": "Example AG",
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
