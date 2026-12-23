package io.github.akolpako.jobscrawler.adapter.in.rest.vacancy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ProblemAssert;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestSliceTest;
import io.github.akolpako.jobscrawler.application.port.in.company.QueryCompaniesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.duplicate.MergeDuplicatesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.LocateVacanciesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.VacancyCity;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.DecideUseCase;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.Decision;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.EvaluationWords;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.QueryVacanciesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.application.port.out.shared.ResultPage;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancySearch;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancySummary;
import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateRefusal;
import io.github.akolpako.jobscrawler.domain.evaluation.Band;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Mark;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria.Rule;
import io.github.akolpako.jobscrawler.domain.evaluation.Evaluation;
import io.github.akolpako.jobscrawler.domain.evaluation.Finding;
import io.github.akolpako.jobscrawler.domain.evaluation.MinusQuote;
import io.github.akolpako.jobscrawler.domain.evaluation.Rating;
import io.github.akolpako.jobscrawler.domain.evaluation.Score;
import io.github.akolpako.jobscrawler.domain.fixture.CvCheckFixture;
import io.github.akolpako.jobscrawler.domain.fixture.FilterResultFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.place.CityPlaces;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.MainLanguage;
import io.github.akolpako.jobscrawler.domain.vacancy.Attrs;
import io.github.akolpako.jobscrawler.domain.vacancy.DuplicateLink;
import io.github.akolpako.jobscrawler.domain.vacancy.Lease;
import io.github.akolpako.jobscrawler.domain.vacancy.SourceRef;
import io.github.akolpako.jobscrawler.domain.vacancy.StatusChange;
import io.github.akolpako.jobscrawler.domain.vacancy.Translation;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyRefusal;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancySnapshot;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyState;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@RestSliceTest
class VacancyControllerTest {

    private static final Instant DISCOVERED_AT = Instant.parse("2026-11-14T08:00:00Z");
    private static final Instant FETCHED_AT = Instant.parse("2026-11-14T08:05:00Z");
    private static final SourceRef SOURCE = new SourceRef(
            "jobsch", "a1", "https://www.jobs.ch/en/vacancies/detail/a1/", LocalDate.of(2026, 11, 13), FETCHED_AT);
    private static final Attrs ATTRS = new Attrs(null, null, null, "de: Fluent", null, "Full-time");
    private static final String SOURCES_JSON = """
            [{"source": "jobsch", "externalId": "a1", "url": "https://www.jobs.ch/en/vacancies/detail/a1/",
              "postedAt": "2026-11-13", "lastSeenAt": "2026-11-14T08:05:00Z"}]""";
    private static final String ATTRS_JSON = """
            {"salaryFrom": null, "salaryTo": null, "currency": null, "language": "de: Fluent", "workplace": null,
             "employmentType": "Full-time"}""";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private QueryVacanciesUseCase vacancies;

    @Autowired
    private DecideUseCase decide;

    @Autowired
    private MergeDuplicatesUseCase duplicates;

    @Autowired
    private LocateVacanciesUseCase places;

    @Autowired
    private QueryCompaniesUseCase companies;

    @Test
    void search_noFilters_returnsPageOfSummaries() {
        Paging paging = new Paging(0, VacancyController.PAGE_SIZE);
        VacancySummary summary = new VacancySummary(
                "v1",
                "Example AG",
                "company-1",
                "Senior Java Engineer",
                "Bern",
                List.of(PlaceFixture.SWITZERLAND),
                VacancyStatus.FILTERED,
                List.of(SOURCE),
                ATTRS,
                LocalDate.of(2026, 11, 13),
                null,
                null,
                List.of(
                        FilterResultFixture.rule("language", "Fluent German required", "German required"),
                        FilterResultFixture.rule("employment", "Contract for 6 months")),
                List.of(),
                List.of(),
                null,
                false,
                null,
                null);
        given(vacancies.wordsOf(List.of(summary)))
                .willReturn(Map.of("v1", new EvaluationWords(List.of(), List.of(), List.of(), null)));
        given(vacancies.search(VacancySearch.ALL, paging)).willReturn(new ResultPage<>(List.of(summary), paging, 1));
        given(places.placesOf(List.of(new VacancyCity("v1", "Bern", List.of(PlaceFixture.SWITZERLAND)))))
                .willReturn(Map.of(
                        "v1",
                        new CityPlaces.Located(List.of(
                                new CityPlaces.PlacePath(PlaceFixture.country().build(), List.of())))));

        assertThat(mvc.get().uri("/api/vacancies")).hasStatusOk().bodyJson().isStrictlyEqualTo("""
                {"items": [{"id": "v1", "company": "Example AG", "companyId": "company-1",
                            "role": "Senior Java Engineer", "city": "Bern",
                            "places": [{"id": "place-ch", "name": "Switzerland", "code": "CH",
                                        "path": ["Switzerland"]}],
                            "remoteSpelling": null, "noPlaceSpelling": null, "status": "filtered", "sources": %s,
                            "attrs": %s, "postedAt": "2026-11-13", "group": null, "score": null,
                            "breakdown": null, "rules": ["language", "employment"],
                            "rulesFound": {"language": "German required"},
                            "titleMatch": null, "watched": false, "closedAt": null,
                            "plus": [], "minus": [], "marks": [], "shortlistedAt": null}],
                 "page": 0, "size": 50, "total": 1}""".formatted(
                        SOURCES_JSON, ATTRS_JSON));
    }

    @Test
    void closedInPreparation_closedVacancy_returnsItsRatingInWordsAndDays() {
        Paging paging = new Paging(1, VacancyController.PAGE_SIZE);
        VacancySummary summary = new VacancySummary(
                "v1",
                "Example AG",
                "company-1",
                "Senior Java Engineer",
                null,
                List.of(),
                VacancyStatus.CLOSED,
                List.of(SOURCE),
                ATTRS,
                LocalDate.of(2026, 11, 13),
                new Rating(
                        Band.YELLOW.key(),
                        List.of(2),
                        List.of(3),
                        "Java team.",
                        new Score(2, 63),
                        List.of(),
                        List.of(),
                        List.of(new Finding(2, "Java 21")),
                        List.of()),
                1,
                List.of(),
                List.of(new Mark("office", null)),
                List.of(),
                null,
                false,
                Instant.parse("2026-11-20T09:00:00Z"),
                Instant.parse("2026-11-16T07:30:00Z"));
        List<VacancySummary> closed = List.of(summary);
        given(vacancies.closedInPreparation(paging)).willReturn(new ResultPage<>(closed, paging, 51));
        given(vacancies.wordsOf(closed))
                .willReturn(Map.of(
                        "v1",
                        new EvaluationWords(
                                List.of(new Rule(2, "Java, Spring, Kafka", 3)),
                                List.of(new Rule(3, "Commute: 3 office days", -1, "Commute")),
                                List.of("Office"),
                                "+3 Java 21; -1 Commute = 2, 63/100")));

        assertThat(mvc.get().uri("/api/vacancies/closed?page=1"))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("""
                {"items": [{"id": "v1", "status": "closed", "group": "yellow", "score": 63,
                            "breakdown": "+3 Java 21; -1 Commute = 2, 63/100",
                            "closedAt": "2026-11-20T09:00:00Z",
                            "plus": [{"n": 2, "text": "Java, Spring, Kafka", "weight": 3, "label": null,
                                      "found": "Java 21"}],
                            "minus": [{"n": 3, "text": "Commute: 3 office days", "weight": -1,
                                       "label": "Commute", "found": null}],
                            "marks": ["Office"],
                            "shortlistedAt": "2026-11-16T07:30:00Z"}],
                 "page": 1, "size": 50, "total": 51}""");
    }

    @Test
    void search_filters_passesThemToSearch() {
        Paging paging = new Paging(2, VacancyController.PAGE_SIZE);
        VacancySearch search =
                new VacancySearch(Set.of(VacancyStatus.TITLE_REJECTED, VacancyStatus.FETCHED), "jobsch", "java");
        given(vacancies.search(search, paging)).willReturn(new ResultPage<>(List.of(), paging, 101));

        assertThat(mvc.get().uri("/api/vacancies?status=title_rejected&status=fetched&source=jobsch&q=java&page=2"))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("""
                        {"items": [], "page": 2, "total": 101}""");
    }

    @Test
    void search_newFilters_passesThemToSearch() {
        Paging paging = new Paging(0, VacancyController.PAGE_SIZE);
        VacancySearch search = new VacancySearch(
                Set.of(VacancyStatus.NEW), null, null, null, "green", "company-1", "language", "launch-1", false);
        given(vacancies.search(search, paging)).willReturn(new ResultPage<>(List.of(), paging, 0));

        assertThat(
                        mvc.get()
                                .uri(
                                        "/api/vacancies?status=new&group=green&companyId=company-1&criterion=language&launchId=launch-1"))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("""
                        {"items": [], "total": 0}""");
    }

    @Test
    void search_unknownStatus_returnsBadRequest() {
        ProblemAssert.assertThat(mvc.get().uri("/api/vacancies?status=hired"))
                .isProblem(HttpStatus.BAD_REQUEST, "Unknown status 'hired'");
    }

    @Test
    void get_storedVacancy_returnsTextAndHistory() {
        Vacancy vacancy = Vacancy.restore(new VacancySnapshot(
                "v1",
                null,
                null,
                "Senior Java Engineer",
                null,
                List.of(SOURCE),
                "We build payment systems in Java.",
                ATTRS,
                VacancyState.of(VacancyStatus.FETCHED),
                Evaluation.NONE,
                List.of(
                        new StatusChange(DISCOVERED_AT, null, VacancyStatus.DISCOVERED, Actor.SYSTEM, List.of(), null),
                        new StatusChange(
                                FETCHED_AT,
                                VacancyStatus.DISCOVERED,
                                VacancyStatus.FETCHED,
                                Actor.SYSTEM,
                                List.of(),
                                null)),
                List.of(),
                null,
                null,
                null,
                null,
                List.of(),
                false,
                1L));
        given(vacancies.find("v1")).willReturn(Optional.of(vacancy));

        assertThat(mvc.get().uri("/api/vacancies/v1")).hasStatusOk().bodyJson().isStrictlyEqualTo("""
                {"id": "v1", "company": null, "postedCompany": null, "companyId": null, "role": "Senior Java Engineer",
                 "city": null, "places": [], "remoteSpelling": null, "noPlaceSpelling": null, "status": "fetched", "sources": %s, "attrs": %s, "postedAt": "2026-11-13",
                 "text": "We build payment systems in Java.", "translation": null, "filter": null, "rating": null,
                         "marks": [], "flags": [],
                 "criteriaVersion": null, "evaluatedAt": null, "rejectReason": null, "rejectLabel": null,
                 "titleMatch": null,
                 "preparation": null, "launchId": null, "lease": null, "duplicateOf": null, "watched": false,
                 "mergedInto": null, "closedReason": null,
                 "decisions": [],
                 "history": [
                   {"at": "2026-11-14T08:00:00Z", "from": null, "to": "discovered", "by": "system", "rules": [],
                    "closedReason": null},
                   {"at": "2026-11-14T08:05:00Z", "from": "discovered", "to": "fetched", "by": "system",
                    "rules": [], "closedReason": null}]}""".formatted(
                        SOURCES_JSON, ATTRS_JSON));
    }

    @Test
    void get_leasedVacancy_returnsBatchStepAndExpiry() {
        Vacancy vacancy = Vacancy.restore(new VacancySnapshot(
                "v1",
                null,
                null,
                "Senior Java Engineer",
                null,
                List.of(SOURCE),
                "We build payment systems in Java.",
                ATTRS,
                VacancyState.of(VacancyStatus.PASSED),
                Evaluation.NONE,
                List.of(),
                List.of(),
                new Lease("b1", VacancyStatus.PASSED, 3, Instant.parse("2026-11-14T08:35:00Z")),
                null,
                null,
                null,
                List.of(),
                false,
                1L));
        given(vacancies.find("v1")).willReturn(Optional.of(vacancy));

        assertThat(mvc.get().uri("/api/vacancies/v1"))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.lease")
                .isEqualTo(Map.of("batchId", "b1", "step", "rating", "expiresAt", "2026-11-14T08:35:00Z"));
    }

    @Test
    void get_preparedWithCheck_returnsThePreparationWithoutTheCheck() {
        given(vacancies.find("v1"))
                .willReturn(Optional.of(VacancyFixture.create()
                        .decided(VacancyStatus.PREPARED)
                        .withCvCheck(CvCheckFixture.parsed().build())
                        .build()));

        assertThat(mvc.get().uri("/api/vacancies/v1"))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.preparation")
                .asMap()
                .containsOnlyKeys("startedAt", "notePath", "files")
                .containsEntry("startedAt", "2026-11-14T08:00:00Z")
                .containsEntry("files", List.of(Map.of("kind", "cv", "path", CvCheckFixture.CV_FILE)));
    }

    @Test
    void get_translatedVacancy_returnsTranslation() {
        given(vacancies.find("v1"))
                .willReturn(Optional.of(VacancyFixture.create()
                        .rated(Band.GREEN, 3)
                        .withTranslation(
                                new Translation("de", MainLanguage.RU, "We build payment systems.", FETCHED_AT))
                        .build()));

        assertThat(mvc.get().uri("/api/vacancies/v1"))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.translation")
                .isEqualTo(Map.of(
                        "sourceLanguage",
                        "de",
                        "targetLanguage",
                        "ru",
                        "text",
                        "We build payment systems.",
                        "at",
                        "2026-11-14T08:05:00Z"));
    }

    @Test
    void search_linkedCompanyRenamed_namesTheCompanyRecord() {
        Paging paging = new Paging(0, VacancyController.PAGE_SIZE);
        VacancySummary summary = summaryAt("Example AG", "company-1");
        given(vacancies.search(VacancySearch.ALL, paging)).willReturn(new ResultPage<>(List.of(summary), paging, 1));
        given(vacancies.wordsOf(List.of(summary)))
                .willReturn(Map.of("v1", new EvaluationWords(List.of(), List.of(), List.of(), null)));
        given(companies.namesOf(Set.of("company-1"))).willReturn(Map.of("company-1", "Gelbe Post AG"));

        assertThat(mvc.get().uri("/api/vacancies")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"items": [{"id": "v1", "company": "Gelbe Post AG", "companyId": "company-1"}]}""");
    }

    @Test
    void search_noStoredCompany_namesTheSitesCompany() {
        Paging paging = new Paging(0, VacancyController.PAGE_SIZE);
        VacancySummary summary = summaryAt("Example AG", null);
        given(vacancies.search(VacancySearch.ALL, paging)).willReturn(new ResultPage<>(List.of(summary), paging, 1));
        given(vacancies.wordsOf(List.of(summary)))
                .willReturn(Map.of("v1", new EvaluationWords(List.of(), List.of(), List.of(), null)));

        assertThat(mvc.get().uri("/api/vacancies")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"items": [{"id": "v1", "company": "Example AG", "companyId": null}]}""");
    }

    @Test
    void get_linkedCompanyRenamed_namesTheCompanyRecordAndTheSitesName() {
        given(vacancies.find("v1"))
                .willReturn(Optional.of(VacancyFixture.create().build()));
        given(companies.namesOf(Set.of("company-1"))).willReturn(Map.of("company-1", "Gelbe Post AG"));

        assertThat(mvc.get().uri("/api/vacancies/v1")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"company": "Gelbe Post AG", "postedCompany": "Example AG", "companyId": "company-1"}""");
    }

    @Test
    void get_linkedCompanyDiffersInCaseOnly_hasNoPostedCompany() {
        given(vacancies.find("v1"))
                .willReturn(Optional.of(VacancyFixture.create().build()));
        given(companies.namesOf(Set.of("company-1"))).willReturn(Map.of("company-1", "EXAMPLE AG"));

        assertThat(mvc.get().uri("/api/vacancies/v1")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"company": "EXAMPLE AG", "postedCompany": null, "companyId": "company-1"}""");
    }

    @Test
    void get_locatedVacancy_returnsItsPlacesWithTheirPaths() {
        Vacancy vacancy = VacancyFixture.create()
                .withCity("Cham")
                .withPlaceIds("place-cham")
                .build();
        Place country = PlaceFixture.country().build();
        Place region = PlaceFixture.region().build();
        Place cham = PlaceFixture.city().withId("place-cham").withName("Cham").build();
        given(vacancies.find("v1")).willReturn(Optional.of(vacancy));
        given(places.placesOf(List.of(new VacancyCity("v1", "Cham", List.of("place-cham")))))
                .willReturn(Map.of(
                        "v1",
                        new CityPlaces.Located(List.of(new CityPlaces.PlacePath(cham, List.of(country, region))))));

        assertThat(mvc.get().uri("/api/vacancies/v1")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"city": "Cham", "remoteSpelling": null,
                 "places": [{"id": "place-cham", "name": "Cham", "code": null,
                             "path": ["Switzerland", "Zug", "Cham"]}]}""");
    }

    @Test
    void get_cityMeaningRemoteWork_returnsTheKeyOfItsSpelling() {
        given(vacancies.find("v1"))
                .willReturn(
                        Optional.of(VacancyFixture.create().withCity("Remote").build()));
        given(places.placesOf(List.of(new VacancyCity("v1", "Remote", List.of()))))
                .willReturn(Map.of("v1", new CityPlaces.Remote("remote")));

        assertThat(mvc.get().uri("/api/vacancies/v1")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"city": "Remote", "places": [], "remoteSpelling": "remote"}""");
    }

    @Test
    void get_cityThatGetsNoPlace_returnsTheKeyOfItsSpelling() {
        given(vacancies.find("v1"))
                .willReturn(Optional.of(
                        VacancyFixture.create().withCity("Opportunity").build()));
        given(places.placesOf(List.of(new VacancyCity("v1", "Opportunity", List.of()))))
                .willReturn(Map.of("v1", new CityPlaces.NoPlace("opportunity")));

        assertThat(mvc.get().uri("/api/vacancies/v1")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"city": "Opportunity", "places": [], "remoteSpelling": null, "noPlaceSpelling": "opportunity"}""");
    }

    @Test
    void get_filteredByTwoRules_returnsEveryRuleInFilterAndHistory() {
        given(vacancies.find("v1"))
                .willReturn(Optional.of(VacancyFixture.create()
                        .filteredBy(
                                List.of(
                                        FilterResultFixture.rule("employment", "Contract for 6 months"),
                                        FilterResultFixture.rule("language", "German C1 required", "German C1")),
                                3)
                        .build()));

        assertThat(mvc.get().uri("/api/vacancies/v1")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"status": "filtered",
                 "filter": {"verdict": "reject",
                            "rules": [{"criterion": "employment", "quote": "Contract for 6 months", "found": null},
                                      {"criterion": "language", "quote": "German C1 required",
                                       "found": "German C1"}],
                            "unconfirmed": [], "step": "filter"},
                 "history": [{"to": "discovered", "rules": []},
                             {"from": "discovered", "to": "filtered", "rules": ["employment", "language"]}]}""");
    }

    @Test
    void get_closedUnseen_namesTheReasonOnTheMoveThatClosedIt() {
        given(vacancies.find("v1"))
                .willReturn(Optional.of(VacancyFixture.create().closedUnseen().build()));

        assertThat(mvc.get().uri("/api/vacancies/v1")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"status": "closed",
                 "history": [{"to": "discovered", "closedReason": null},
                             {"from": "discovered", "to": "closed", "closedReason": "unseen"}]}""");
    }

    @Test
    void get_passedWithUnconfirmedRule_returnsItAsUnconfirmed() {
        given(vacancies.find("v1"))
                .willReturn(Optional.of(VacancyFixture.create()
                        .passedUnconfirmed("language", "German C1 required", 3)
                        .build()));

        assertThat(mvc.get().uri("/api/vacancies/v1")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"status": "passed",
                 "filter": {"verdict": "pass", "rules": [],
                            "unconfirmed": [{"criterion": "language", "quote": "German C1 required"}],
                            "step": "filter"}}""");
    }

    @Test
    void get_unknownId_returnsNotFound() {
        given(vacancies.find("v9")).willReturn(Optional.empty());

        ProblemAssert.assertThat(mvc.get().uri("/api/vacancies/v9")).isProblem(HttpStatus.NOT_FOUND, "No vacancy v9");
    }

    @Test
    void get_ratedVacancy_returnsEvaluation() {
        given(vacancies.find("v1"))
                .willReturn(
                        Optional.of(VacancyFixture.create().rated(Band.GREEN, 3).build()));

        assertThat(mvc.get().uri("/api/vacancies/v1")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"status": "new", "filter": {"verdict": "pass", "rules": [], "unconfirmed": [], "step": "filter"},
                 "rating": {"group": "green", "plus": [1], "minus": [], "summary": "Lead scope.", "raw": 2,
                            "score": 85},
                 "criteriaVersion": 3, "evaluatedAt": "2026-11-14T09:00:00Z"}""");
    }

    @Test
    void get_ratedWithQuotes_returnsOnlyQuotesFoundInText() {
        Rating rating = new Rating(
                "yellow",
                List.of(1),
                List.of(2, 3),
                "Consultancy.",
                new Score(-2, 50),
                List.of(new MinusQuote(2, "We are a consulting firm.")),
                List.of(new MinusQuote(3, "Not in text")),
                List.of(),
                List.of());
        given(vacancies.find("v1"))
                .willReturn(
                        Optional.of(VacancyFixture.create().ratedAs(rating, 3).build()));

        assertThat(mvc.get().uri("/api/vacancies/v1"))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.rating.minusQuotes")
                .isEqualTo(List.of(Map.of("n", 2, "quote", "We are a consulting firm.")));
    }

    @Test
    void get_ratedWithFindings_returnsThem() {
        given(vacancies.find("v1"))
                .willReturn(
                        Optional.of(VacancyFixture.create().ratedWithFindings(3).build()));

        assertThat(mvc.get().uri("/api/vacancies/v1")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"rating": {"plusFound": [{"n": 1, "words": "Staff scope"}],
                            "minusFound": [{"n": 2, "words": "Client placements"}]}}""");
    }

    @Test
    void get_ratedWithoutFindings_returnsEmptyLists() {
        given(vacancies.find("v1"))
                .willReturn(
                        Optional.of(VacancyFixture.create().rated(Band.GREEN, 3).build()));

        assertThat(mvc.get().uri("/api/vacancies/v1")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"rating": {"plusFound": [], "minusFound": []}}""");
    }

    @Test
    void setStatus_rejectedWithReason_decidesAsUser() {
        given(decide.decide("v1", new Decision.Reject("consulting"), Actor.USER))
                .willReturn(VacancyFixture.create()
                        .withLegacyRejectReason("consulting")
                        .decided(VacancyStatus.REJECTED)
                        .build());

        assertThat(mvc.patch()
                        .uri("/api/vacancies/v1/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"rejected\", \"reason\": \" consulting \"}"))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("""
                        {"id": "v1", "status": "rejected", "rejectReason": "consulting"}""");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            shortlisted | SHORTLISTED
            applied     | APPLIED
            new         | NEW
            fetched     | FETCHED
            """)
    void setStatus_otherDecisions_areDecidedAsUser(String status, VacancyStatus stored) {
        given(decide.decide(eq("v1"), any(), eq(Actor.USER)))
                .willReturn(VacancyFixture.create().decided(stored).build());

        mvc.patch()
                .uri("/api/vacancies/v1/status")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\": \"" + status + "\"}")
                .exchange();

        Decision expected = switch (status) {
            case "shortlisted" -> new Decision.Shortlist();
            case "applied" -> new Decision.Applied();
            case "new" -> new Decision.BackToReview();
            default -> new Decision.ReturnToQueue();
        };
        verify(decide).decide("v1", expected, Actor.USER);
    }

    @Test
    void setStatus_rejectedWithoutReason_returnsBadRequest() {
        ProblemAssert.assertThat(mvc.patch()
                        .uri("/api/vacancies/v1/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"rejected\"}"))
                .isProblem(HttpStatus.BAD_REQUEST, "A rejection needs a reason");
        verifyNoInteractions(decide);
    }

    @Test
    void setStatus_statusNotForTheUser_returnsBadRequest() {
        ProblemAssert.assertThat(mvc.patch()
                        .uri("/api/vacancies/v1/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"passed\"}"))
                .isProblem(HttpStatus.BAD_REQUEST, "status must be shortlisted, rejected, applied, new or fetched");
        verifyNoInteractions(decide);
    }

    @Test
    void setStatus_invalidValue_returnsBadRequest() {
        given(decide.decide("v1", new Decision.Reject("far"), Actor.USER))
                .willThrow(new InvalidValueException(VacancyRefusal.SOURCE_LANGUAGE.with("far")));

        ProblemAssert.assertThat(mvc.patch()
                        .uri("/api/vacancies/v1/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"rejected\", \"reason\": \"far\"}"))
                .isProblem(
                        HttpStatus.BAD_REQUEST,
                        "sourceLanguage must be an ISO 639-1 code such as de or fr, not \"far\"");
    }

    @Test
    void setStatus_transitionNotAllowed_returnsConflict() {
        given(decide.decide("v1", new Decision.Shortlist(), Actor.USER))
                .willThrow(new IllegalTransitionException(
                        VacancyRefusal.UNEXPECTED_STATUS.with("v1", "FETCHED", "[NEW]")));

        ProblemAssert.assertThat(mvc.patch()
                        .uri("/api/vacancies/v1/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"shortlisted\"}"))
                .isProblem(HttpStatus.CONFLICT, "Vacancy v1 is FETCHED, expected [NEW]");
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void setStatus_useCaseFails_returnsInternalErrorAndLogsTheStack(CapturedOutput output) {
        given(decide.decide("v1", new Decision.Shortlist(), Actor.USER)).willThrow(new NullPointerException("boom"));

        ProblemAssert.assertThat(mvc.patch()
                        .uri("/api/vacancies/v1/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"shortlisted\"}"))
                .isProblem(HttpStatus.INTERNAL_SERVER_ERROR, "Internal error, see the server log");
        assertThat(output.getOut())
                .contains("ERROR")
                .contains("Request failed")
                .contains("java.lang.NullPointerException: boom")
                .contains("\tat io.github.akolpako.jobscrawler.adapter.in.rest.vacancy.VacancyController");
    }

    @Test
    void setStatus_bodyNotJson_returnsBadRequestOfSpring() {
        ProblemAssert.assertThat(mvc.patch()
                        .uri("/api/vacancies/v1/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("not json"))
                .isProblem(HttpStatus.BAD_REQUEST, "Failed to read request");
    }

    @Test
    void setStatus_unknownVacancy_returnsNotFound() {
        given(decide.decide("v9", new Decision.Shortlist(), Actor.USER)).willThrow(new UnknownVacancyException("v9"));

        ProblemAssert.assertThat(mvc.patch()
                        .uri("/api/vacancies/v9/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"shortlisted\"}"))
                .isProblem(HttpStatus.NOT_FOUND, "No vacancy v9");
    }

    @Test
    void watch_ratedNew_returnsItWatched() {
        given(decide.watch("v1", true))
                .willReturn(
                        VacancyFixture.create().rated(Band.GREEN, 1).watched().build());

        assertThat(mvc.put().uri("/api/vacancies/v1/watch"))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("""
                {"id": "v1", "status": "new", "watched": true}""");
    }

    @Test
    void unwatch_watched_returnsItNotWatched() {
        given(decide.watch("v1", false))
                .willReturn(VacancyFixture.create().rated(Band.GREEN, 1).build());

        assertThat(mvc.delete().uri("/api/vacancies/v1/watch"))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("""
                {"id": "v1", "watched": false}""");
    }

    @Test
    void watch_notNew_returnsConflict() {
        given(decide.watch("v1", true))
                .willThrow(new IllegalTransitionException(
                        VacancyRefusal.UNEXPECTED_STATUS.with("v1", "SHORTLISTED", "[NEW]")));

        ProblemAssert.assertThat(mvc.put().uri("/api/vacancies/v1/watch"))
                .isProblem(HttpStatus.CONFLICT, "Vacancy v1 is SHORTLISTED, expected [NEW]");
    }

    @Test
    void watch_unknownVacancy_returnsNotFound() {
        given(decide.watch("v9", true)).willThrow(new UnknownVacancyException("v9"));

        ProblemAssert.assertThat(mvc.put().uri("/api/vacancies/v9/watch"))
                .isProblem(HttpStatus.NOT_FOUND, "No vacancy v9");
    }

    @Test
    void addNote_text_returnsCreatedVacancyWithNote() {
        Vacancy noted = VacancyFixture.create().rated(Band.GREEN, 1).build();
        noted.addDecision("Ask about the office", FETCHED_AT);
        given(decide.addNote("v1", "Ask about the office")).willReturn(noted);

        assertThat(mvc.post()
                        .uri("/api/vacancies/v1/decisions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\": \"Ask about the office\"}"))
                .hasStatus(HttpStatus.CREATED)
                .bodyJson()
                .isLenientlyEqualTo("""
                        {"decisions": [{"at": "2026-11-14T08:05:00Z", "text": "Ask about the office"}]}""");
    }

    @Test
    void addNote_noText_returnsBadRequest() {
        ProblemAssert.assertThat(mvc.post()
                        .uri("/api/vacancies/v1/decisions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .isProblem(HttpStatus.BAD_REQUEST, "text is required");
    }

    @Test
    void merge_noBody_mergesIntoTheLinkedVacancyAndReturnsThePrimary() {
        given(duplicates.merge("v2", null, Actor.USER))
                .willReturn(VacancyFixture.create()
                        .rated(Band.GREEN, 1)
                        .alsoOn("linkedin", "4000000101")
                        .build());

        assertThat(mvc.post().uri("/api/vacancies/v2/merge"))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("""
                {"id": "v1", "status": "new",
                 "sources": [{"source": "jobsch", "externalId": "a1"},
                             {"source": "linkedin", "externalId": "4000000101"}]}""");
    }

    @Test
    void merge_into_mergesIntoTheNamedVacancy() {
        given(duplicates.merge("v2", "v1", Actor.USER))
                .willReturn(VacancyFixture.create().rated(Band.GREEN, 1).build());

        assertThat(mvc.post()
                        .uri("/api/vacancies/v2/merge")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"into\": \"v1\"}"))
                .hasStatusOk();
    }

    @Test
    void merge_notLinked_returnsBadRequest() {
        given(duplicates.merge("v2", null, Actor.USER))
                .willThrow(new InvalidValueException(DuplicateRefusal.NOT_LINKED.with("v2")));

        ProblemAssert.assertThat(mvc.post().uri("/api/vacancies/v2/merge"))
                .isProblem(
                        HttpStatus.BAD_REQUEST,
                        "Vacancy v2 is linked to no duplicate: name the vacancy to merge it into");
    }

    @Test
    void merge_vacancyTheUserWorksOn_returnsConflict() {
        given(duplicates.merge("v2", null, Actor.USER))
                .willThrow(new IllegalTransitionException(VacancyRefusal.IN_USER_WORK.with("v2", "SHORTLISTED")));

        ProblemAssert.assertThat(mvc.post().uri("/api/vacancies/v2/merge"))
                .isProblem(
                        HttpStatus.CONFLICT,
                        "Vacancy v2 is SHORTLISTED: the user works on it, so it is not merged away; reject it instead");
    }

    @Test
    void merge_unknownInto_returnsNotFoundForIt() {
        given(duplicates.merge("v2", "v9", Actor.USER)).willThrow(new UnknownVacancyException("v9"));

        ProblemAssert.assertThat(mvc.post()
                        .uri("/api/vacancies/v2/merge")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"into\": \"v9\"}"))
                .isProblem(HttpStatus.NOT_FOUND, "No vacancy v9");
    }

    @Test
    void split_merged_returnsTheVacancyBackInTheEvaluation() {
        given(duplicates.split("v2", Actor.USER))
                .willReturn(VacancyFixture.create().withId("v2").fetched().build());

        assertThat(mvc.post().uri("/api/vacancies/v2/split"))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("""
                {"id": "v2", "status": "fetched", "mergedInto": null}""");
    }

    @Test
    void split_notMerged_returnsConflict() {
        given(duplicates.split("v2", Actor.USER))
                .willThrow(
                        new IllegalTransitionException(VacancyRefusal.UNEXPECTED_STATUS.with("v2", "NEW", "[MERGED]")));

        ProblemAssert.assertThat(mvc.post().uri("/api/vacancies/v2/split"))
                .isProblem(HttpStatus.CONFLICT, "Vacancy v2 is NEW, expected [MERGED]");
    }

    @Test
    void split_unknown_returnsNotFound() {
        given(duplicates.split("v404", Actor.USER)).willThrow(new UnknownVacancyException("v404"));

        ProblemAssert.assertThat(mvc.post().uri("/api/vacancies/v404/split"))
                .isProblem(HttpStatus.NOT_FOUND, "No vacancy v404");
    }

    @Test
    void get_merged_returnsItsPrimary() {
        given(vacancies.find("v2"))
                .willReturn(Optional.of(
                        VacancyFixture.create().withId("v2").merged("v1").build()));

        assertThat(mvc.get().uri("/api/vacancies/v2")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"id": "v2", "status": "merged", "mergedInto": "v1"}""");
    }

    @Test
    void get_closedUnseen_returnsItsReason() {
        given(vacancies.find("v2"))
                .willReturn(Optional.of(
                        VacancyFixture.create().withId("v2").closedUnseen().build()));

        assertThat(mvc.get().uri("/api/vacancies/v2")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"id": "v2", "status": "closed", "closedReason": "unseen"}""");
    }

    @Test
    void notDuplicate_linked_returnsTheVacancyWithoutLink() {
        given(duplicates.notDuplicate("v2", Actor.USER))
                .willReturn(VacancyFixture.create().withId("v2").fetched().build());

        assertThat(mvc.delete().uri("/api/vacancies/v2/duplicate"))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("""
                {"id": "v2", "duplicateOf": null}""");
    }

    @Test
    void notDuplicate_notLinked_returnsConflict() {
        given(duplicates.notDuplicate("v2", Actor.USER))
                .willThrow(new IllegalTransitionException(VacancyRefusal.NOT_LINKED.with("v2")));

        ProblemAssert.assertThat(mvc.delete().uri("/api/vacancies/v2/duplicate"))
                .isProblem(HttpStatus.CONFLICT, "Vacancy v2 is not linked to a duplicate");
    }

    @Test
    void get_linkedVacancy_returnsTheLink() {
        given(vacancies.find("v2"))
                .willReturn(Optional.of(VacancyFixture.create()
                        .withId("v2")
                        .fetched()
                        .withDuplicateOf(new DuplicateLink("v1", 0.74, DuplicateLink.Kind.DOUBTFUL))
                        .build()));

        assertThat(mvc.get().uri("/api/vacancies/v2")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"duplicateOf": {"vacancyId": "v1", "similarity": 0.74, "kind": "doubtful"}}""");
    }

    private static VacancySummary summaryAt(String company, @Nullable String companyId) {
        return new VacancySummary(
                "v1",
                company,
                companyId,
                "Senior Java Engineer",
                null,
                List.of(),
                VacancyStatus.FETCHED,
                List.of(SOURCE),
                ATTRS,
                null,
                null,
                null,
                List.of(),
                List.of(),
                List.of(),
                null,
                false,
                null,
                null);
    }
}
