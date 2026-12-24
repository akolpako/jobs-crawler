package io.github.akolpako.jobscrawler.adapter.in.rest.duplicate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ProblemAssert;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestSliceTest;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectionInProgressException;
import io.github.akolpako.jobscrawler.application.port.in.collect.DuplicateRecheck;
import io.github.akolpako.jobscrawler.application.port.in.collect.RecheckDuplicatesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.duplicate.DuplicatePair;
import io.github.akolpako.jobscrawler.application.port.in.duplicate.QueryDuplicatesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.duplicate.RelatedVacancy;
import io.github.akolpako.jobscrawler.application.port.in.duplicate.VacancyComparison;
import io.github.akolpako.jobscrawler.application.port.in.place.LocateVacanciesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.VacancyCity;
import io.github.akolpako.jobscrawler.application.port.in.vacancy.UnknownVacancyException;
import io.github.akolpako.jobscrawler.application.port.out.shared.Paging;
import io.github.akolpako.jobscrawler.application.port.out.shared.ResultPage;
import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateDecision;
import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateRefusal;
import io.github.akolpako.jobscrawler.domain.duplicate.JournalVerdict;
import io.github.akolpako.jobscrawler.domain.duplicate.PairRule;
import io.github.akolpako.jobscrawler.domain.duplicate.PairVerdict;
import io.github.akolpako.jobscrawler.domain.duplicate.TextComparison;
import io.github.akolpako.jobscrawler.domain.duplicate.UserVerdict;
import io.github.akolpako.jobscrawler.domain.evaluation.Band;
import io.github.akolpako.jobscrawler.domain.fixture.DuplicateDecisionFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.place.CityPlaces;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.vacancy.DuplicateLink;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@RestSliceTest
class DuplicateControllerTest {

    private static final Paging FIRST_PAGE = new Paging(0, DuplicateController.PAGE_SIZE);

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private QueryDuplicatesUseCase duplicates;

    @Autowired
    private LocateVacanciesUseCase places;

    @Autowired
    private RecheckDuplicatesUseCase recheck;

    private static Vacancy earlier() {
        return VacancyFixture.create().withId("vacancy-2").rated(Band.GREEN, 1).build();
    }

    private static Vacancy later() {
        return VacancyFixture.create()
                .withId("vacancy-1")
                .withSource("linkedin")
                .fetched()
                .build();
    }

    private static DuplicateDecision doubtful() {
        return DuplicateDecisionFixture.checked()
                .withVerdict(PairVerdict.DOUBTFUL, PairRule.SIMILAR_TEXT)
                .build();
    }

    @Test
    void pairs_verdicts_listsThePairsWithTheirLatestDecisionAndCheck() {
        DuplicateDecision merged =
                DuplicateDecisionFixture.byUser(UserVerdict.MERGED).build();
        given(duplicates.pairs(Set.of(JournalVerdict.MERGED, JournalVerdict.DOUBTFUL), FIRST_PAGE))
                .willReturn(new ResultPage<>(
                        List.of(new DuplicatePair(merged, doubtful(), later(), earlier())), FIRST_PAGE, 1));

        assertThat(mvc.get().uri("/api/duplicates?verdict=merged&verdict=doubtful"))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("""
                        {"items": [{"decision": {"at": "2026-11-14T08:00:00Z", "by": "user",
                                                 "vacancyId": "vacancy-1", "otherId": "vacancy-2",
                                                 "pairKey": "vacancy-1:vacancy-2", "verdict": "merged",
                                                 "rule": "user", "runId": null, "signals": null,
                                                 "threshold": null},
                                    "checked": {"by": "system", "verdict": "doubtful", "rule": "similar_text",
                                                "runId": "run-1", "threshold": 0.9,
                                                "signals": {"containment": 0.95, "jaccard": 0.8,
                                                            "lengthRatio": 0.9, "words": [400, 420],
                                                            "title": "same", "levelConflict": false,
                                                            "place": "same", "reference": "none",
                                                            "sameSite": false, "otherListed": false,
                                                            "otherStatus": "open"}},
                                    "vacancy": {"id": "vacancy-1", "role": "Senior Software Engineer",
                                                "status": "fetched", "sources": [{"source": "linkedin"}]},
                                    "other": {"id": "vacancy-2", "status": "new"}}],
                         "page": 0, "size": 50, "total": 1}""");
    }

    @Test
    void pairs_withoutVerdict_listsEveryPair() {
        given(duplicates.pairs(Set.of(), FIRST_PAGE)).willReturn(new ResultPage<>(List.of(), FIRST_PAGE, 0));

        assertThat(mvc.get().uri("/api/duplicates"))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("{\"items\": [], \"total\": 0}");
    }

    @Test
    void pairs_counts_nameEveryVerdictWhateverTheOnesAsked() {
        given(duplicates.pairs(Set.of(JournalVerdict.DOUBTFUL), FIRST_PAGE))
                .willReturn(new ResultPage<>(List.of(), FIRST_PAGE, 0));
        given(duplicates.pairCounts()).willReturn(Map.of(JournalVerdict.MERGED, 13L, JournalVerdict.NOT_DUPLICATE, 1L));

        assertThat(mvc.get().uri("/api/duplicates?verdict=doubtful"))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.counts")
                .isEqualTo(Map.of(
                        "merged", 13,
                        "merged_hidden", 0,
                        "parallel", 0,
                        "reposted", 0,
                        "doubtful", 0,
                        "none", 0,
                        "not_duplicate", 1,
                        "split", 0));
    }

    @Test
    void pairs_vacancyNoLongerStored_isNull() {
        given(duplicates.pairs(Set.of(), FIRST_PAGE))
                .willReturn(new ResultPage<>(
                        List.of(new DuplicatePair(doubtful(), doubtful(), null, earlier())), FIRST_PAGE, 1));

        assertThat(mvc.get().uri("/api/duplicates"))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("{\"items\": [{\"vacancy\": null, \"other\": {\"id\": \"vacancy-2\"}}]}");
    }

    @Test
    void pairs_placesOfTheVacancies_areShown() {
        Vacancy located = VacancyFixture.create()
                .withId("vacancy-2")
                .withPlaceIds(PlaceFixture.SWITZERLAND)
                .rated(Band.GREEN, 1)
                .build();
        given(duplicates.pairs(Set.of(), FIRST_PAGE))
                .willReturn(new ResultPage<>(
                        List.of(new DuplicatePair(doubtful(), doubtful(), null, located)), FIRST_PAGE, 1));
        given(places.placesOf(List.of(new VacancyCity("vacancy-2", "Bern", List.of(PlaceFixture.SWITZERLAND)))))
                .willReturn(Map.of(
                        "vacancy-2",
                        new CityPlaces.Located(List.of(
                                new CityPlaces.PlacePath(PlaceFixture.country().build(), List.of())))));

        assertThat(mvc.get().uri("/api/duplicates")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"items": [{"other": {"places": [{"id": "place-ch", "name": "Switzerland", "code": "CH",
                                                  "path": ["Switzerland"]}],
                                      "remoteSpelling": null}}]}""");
    }

    @Test
    void pairs_cityThatGetsNoPlace_carriesTheKeyOfItsSpelling() {
        Vacancy undecided = VacancyFixture.create()
                .withId("vacancy-2")
                .withCity("Opportunity")
                .rated(Band.GREEN, 1)
                .build();
        given(duplicates.pairs(Set.of(), FIRST_PAGE))
                .willReturn(new ResultPage<>(
                        List.of(new DuplicatePair(doubtful(), doubtful(), null, undecided)), FIRST_PAGE, 1));
        given(places.placesOf(List.of(new VacancyCity("vacancy-2", "Opportunity", List.of()))))
                .willReturn(Map.of("vacancy-2", new CityPlaces.NoPlace("opportunity")));

        assertThat(mvc.get().uri("/api/duplicates")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"items": [{"other": {"city": "Opportunity", "places": [], "remoteSpelling": null,
                                      "noPlaceSpelling": "opportunity"}}]}""");
    }

    @Test
    void pairs_unknownVerdict_isRefused() {
        ProblemAssert.assertThat(mvc.get().uri("/api/duplicates?verdict=maybe"))
                .isProblem(HttpStatus.BAD_REQUEST, "Unknown verdict 'maybe'");
    }

    @Test
    void decisions_pair_listsItsEntries() {
        given(duplicates.decisions("vacancy-1", "vacancy-2")).willReturn(List.of(doubtful()));

        assertThat(mvc.get().uri("/api/duplicates/decisions?vacancyId=vacancy-1&otherId=vacancy-2"))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("[{\"verdict\": \"doubtful\", \"pairKey\": \"vacancy-1:vacancy-2\"}]");
    }

    @Test
    void decisions_vacancy_listsEveryEntryOfIt() {
        given(duplicates.decisions("vacancy-1", null))
                .willReturn(List.of(
                        doubtful(),
                        DuplicateDecisionFixture.byUser(UserVerdict.SPLIT).build()));

        assertThat(mvc.get().uri("/api/duplicates/decisions?vacancyId=vacancy-1"))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("[{\"verdict\": \"doubtful\"}, {\"verdict\": \"split\", \"by\": \"user\"}]");
    }

    @Test
    void related_chain_givesEveryMemberWithItsTie() {
        Vacancy primary =
                VacancyFixture.create().withId("vacancy-3").rated(Band.GREEN, 1).build();
        Vacancy merged =
                VacancyFixture.create().withId("vacancy-2").merged("vacancy-3").build();
        Vacancy linked = VacancyFixture.create()
                .withId("vacancy-1")
                .fetched()
                .withDuplicateOf(new DuplicateLink("vacancy-2", 0.74, DuplicateLink.Kind.DOUBTFUL))
                .build();
        DuplicateDecision merge = DuplicateDecisionFixture.checked()
                .withPair("vacancy-2", "vacancy-3")
                .build();
        given(duplicates.related("vacancy-1"))
                .willReturn(List.of(
                        new RelatedVacancy(primary, null),
                        new RelatedVacancy(merged, merge),
                        new RelatedVacancy(linked, null)));

        assertThat(mvc.get().uri("/api/vacancies/vacancy-1/related"))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("""
                {"id": "vacancy-1",
                 "members": [{"vacancy": {"id": "vacancy-3", "status": "new"}, "mergedInto": null,
                              "duplicateOf": null, "decision": null},
                             {"vacancy": {"id": "vacancy-2", "status": "merged"}, "mergedInto": "vacancy-3",
                              "duplicateOf": null, "decision": {"verdict": "merged", "otherId": "vacancy-3"}},
                             {"vacancy": {"id": "vacancy-1", "status": "fetched"}, "mergedInto": null,
                              "duplicateOf": {"vacancyId": "vacancy-2", "similarity": 0.74, "kind": "doubtful"},
                              "decision": null}]}""");
    }

    @Test
    void related_unknownVacancy_isNotFound() {
        given(duplicates.related("vacancy-9")).willThrow(new UnknownVacancyException("vacancy-9"));

        ProblemAssert.assertThat(mvc.get().uri("/api/vacancies/vacancy-9/related"))
                .isProblem(HttpStatus.NOT_FOUND, "No vacancy vacancy-9");
    }

    @Test
    void compare_twoTexts_givesTheTextsWithTheirChunks() {
        Vacancy one = VacancyFixture.create()
                .withId("vacancy-1")
                .withText("We build Java payment systems.")
                .fetched()
                .build();
        Vacancy other = VacancyFixture.create()
                .withId("vacancy-2")
                .withText("Java payment systems in Bern")
                .fetched()
                .build();
        given(duplicates.compare("vacancy-1", "vacancy-2"))
                .willReturn(new VacancyComparison(
                        one,
                        other,
                        TextComparison.of("We build Java payment systems.", "Java payment systems in Bern")));

        assertThat(mvc.get().uri("/api/vacancies/vacancy-1/compare/vacancy-2"))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("""
                        {"vacancy": {"vacancy": {"id": "vacancy-1"}, "text": "We build Java payment systems.",
                                     "chunks": [{"start": 0, "end": 8, "kind": "own"},
                                                {"start": 9, "end": 29, "kind": "common"}]},
                         "other": {"vacancy": {"id": "vacancy-2"}, "text": "Java payment systems in Bern",
                                   "chunks": [{"start": 0, "end": 20, "kind": "common"},
                                              {"start": 21, "end": 28, "kind": "own"}]},
                         "containment": 0.3333333333333333, "lengthRatio": 1.0, "jaccard": 0.2,
                         "words": [5, 5]}""");
    }

    @Test
    void compare_itself_isRefused() {
        given(duplicates.compare("vacancy-1", "vacancy-1"))
                .willThrow(new InvalidValueException(DuplicateRefusal.SELF_COMPARE.with("vacancy-1")));

        ProblemAssert.assertThat(mvc.get().uri("/api/vacancies/vacancy-1/compare/vacancy-1"))
                .isProblem(HttpStatus.BAD_REQUEST, "Vacancy vacancy-1 is compared with another vacancy, not itself");
    }

    @Test
    void compare_unknownVacancy_isNotFound() {
        given(duplicates.compare("vacancy-1", "vacancy-9")).willThrow(new UnknownVacancyException("vacancy-9"));

        ProblemAssert.assertThat(mvc.get().uri("/api/vacancies/vacancy-1/compare/vacancy-9"))
                .isProblem(HttpStatus.NOT_FOUND, "No vacancy vacancy-9");
    }

    @Test
    void recheck_done_answersTheCountsWithEveryVerdict() {
        given(recheck.recheck())
                .willReturn(new DuplicateRecheck(
                        "recheck-2026-11-27T12:00:00Z",
                        5,
                        1,
                        1,
                        Map.of(PairVerdict.DOUBTFUL, 2, PairVerdict.NONE, 1),
                        List.of("vacancy vacancy-9: No vacancy vacancy-8")));

        assertThat(mvc.post().uri("/api/duplicates/recheck"))
                .hasStatusOk()
                .bodyJson()
                .isStrictlyEqualTo("""
                {"passId": "recheck-2026-11-27T12:00:00Z", "reviewed": 5, "skipped": 1, "alone": 1, "checked": 3,
                 "verdicts": {"merged": 0, "merged_hidden": 0, "parallel": 0, "reposted": 0, "doubtful": 2,
                              "none": 1},
                 "errors": ["vacancy vacancy-9: No vacancy vacancy-8"]}""");
    }

    @Test
    void recheck_collectionRunning_isConflict() {
        given(recheck.recheck()).willThrow(new CollectionInProgressException(List.of("run-1")));

        ProblemAssert.assertThat(mvc.post().uri("/api/duplicates/recheck"))
                .isProblem(HttpStatus.CONFLICT, "A collection is already running: runs run-1");
    }
}
