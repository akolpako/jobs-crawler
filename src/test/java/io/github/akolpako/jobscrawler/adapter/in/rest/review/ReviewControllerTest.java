package io.github.akolpako.jobscrawler.adapter.in.rest.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestSliceTest;
import io.github.akolpako.jobscrawler.application.port.in.company.QueryCompaniesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.LocateVacanciesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.VacancyCity;
import io.github.akolpako.jobscrawler.application.port.in.review.Review;
import io.github.akolpako.jobscrawler.application.port.in.review.ReviewUseCase;
import io.github.akolpako.jobscrawler.domain.company.Company;
import io.github.akolpako.jobscrawler.domain.evaluation.Band;
import io.github.akolpako.jobscrawler.domain.evaluation.Criteria;
import io.github.akolpako.jobscrawler.domain.fixture.CompanyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.place.CityPlaces;
import io.github.akolpako.jobscrawler.domain.vacancy.DuplicateLink;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@RestSliceTest
class ReviewControllerTest {

    private static final Review.Duplicates NO_DUPLICATES =
            new Review.Duplicates("Possible duplicates", "Texts differ too much", 0.9, List.of());
    private static final Review.ReviewList NO_REJECTED =
            new Review.ReviewList("rejected", "Rejected", "Turned down lately", List.of());
    private static final Instant HALF_PAST_MIDNIGHT_16_NOV_ZURICH = Instant.parse("2026-11-15T23:30:00Z");

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private ReviewUseCase review;

    @Autowired
    private LocateVacanciesUseCase places;

    @Autowired
    private QueryCompaniesUseCase companies;

    @Test
    void review_watchListRowOfWatchedCompany_hasScoreRuleTextsFlagsWithUnclearRedFlagsAndCompanyWatched() {
        Company company = CompanyFixture.create().withWatch().build();
        Review.ReviewRow row = new Review.ReviewRow(
                VacancyFixture.create().rated(Band.GREEN, 3).build(),
                company,
                List.of(new Criteria.Rule(1, "Lead scope", 2)),
                List.of(new Criteria.Rule(5, "A flag", 0)),
                List.of(new Review.ReviewFlag("office", "Office", false, "Office days not stated")),
                List.of(new Company.RedFlag("Layoffs", "https://example.com", YearMonth.of(2026, 3))));
        given(review.review())
                .willReturn(new Review(
                        3,
                        List.of(new Review.ReviewList(
                                "watch", "Watch list", "Companies on the watch list", List.of(row))),
                        NO_DUPLICATES,
                        NO_REJECTED,
                        List.of(),
                        2,
                        5));

        assertThat(mvc.get().uri("/api/review")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"criteriaVersion": 3,
                 "lists": [{"key": "watch", "name": "Watch list", "rule": "Companies on the watch list", "count": 1,
                            "rows": [{"id": "v1", "role": "Senior Software Engineer", "company": "Example AG",
                                      "companyId": "company-1", "postedAt": "2026-11-13", "group": "green",
                                      "raw": 2, "score": 85, "breakdown": "+2 Lead scope; 0 A flag = 2, 85/100",
                                      "plus": [{"n": 1, "text": "Lead scope", "weight": 2}],
                                      "minus": [{"n": 5, "text": "A flag", "weight": 0}],
                                      "flags": [{"key": "office", "label": "Office", "system": false,
                                                 "unclear": "Office days not stated"}],
                                      "summary": "Lead scope.",
                                      "redFlags": [{"fact": "Layoffs", "source": "https://example.com",
                                                    "date": "2026-03"}],
                                      "watched": false, "companyWatched": true}]},
                           {"key": "duplicates", "name": "Possible duplicates", "rule": "Texts differ too much",
                            "count": 0, "rows": []},
                           {"key": "rejected", "name": "Rejected", "rule": "Turned down lately",
                            "count": 0, "rows": []}],
                 "dedupThreshold": 0.9,
                 "lastCollects": [],
                 "applications": {"thisMonth": 2, "total": 5}}""");
    }

    @Test
    void review_rowWithFindings_givesEachRuleWhatTheTextShows() {
        Review.ReviewRow row = new Review.ReviewRow(
                VacancyFixture.create().ratedWithFindings(3).build(),
                null,
                List.of(new Criteria.Rule(1, "Lead scope", 2)),
                List.of(new Criteria.Rule(2, "Consulting firm", -2, "Consulting")),
                List.of(),
                List.of());
        given(review.review())
                .willReturn(new Review(
                        3,
                        List.of(new Review.ReviewList("yellow", "Yellow", "Score 50 to 79", List.of(row))),
                        NO_DUPLICATES,
                        NO_REJECTED,
                        List.of(),
                        0,
                        0));

        assertThat(mvc.get().uri("/api/review"))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.lists[0].rows[0].minus")
                .isEqualTo(List.of(Map.of(
                        "n",
                        2,
                        "text",
                        "Consulting firm",
                        "weight",
                        -2,
                        "label",
                        "Consulting",
                        "found",
                        "Client placements")));
    }

    @Test
    void review_watchListRowWatchedByUser_isWatchedWithoutCompanyWatch() {
        Review.ReviewRow row = new Review.ReviewRow(
                VacancyFixture.create().rated(Band.GREEN, 3).watched().build(),
                CompanyFixture.create().build(),
                List.of(),
                List.of(),
                List.of(),
                List.of());
        given(review.review())
                .willReturn(new Review(
                        3,
                        List.of(new Review.ReviewList(
                                "watch", "Watch list", "Companies and vacancies on hold", List.of(row))),
                        NO_DUPLICATES,
                        NO_REJECTED,
                        List.of(),
                        0,
                        0));

        assertThat(mvc.get().uri("/api/review")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"lists": [{"key": "watch", "rows": [{"id": "v1", "watched": true, "companyWatched": false}]},
                           {"key": "duplicates"}, {"key": "rejected"}]}""");
    }

    @Test
    void review_rowOfRenamedCompany_namesTheCompanyRecord() {
        Review.ReviewRow row = new Review.ReviewRow(
                VacancyFixture.create().rated(Band.GREEN, 3).build(),
                CompanyFixture.create().build(),
                List.of(),
                List.of(),
                List.of(),
                List.of());
        given(review.review())
                .willReturn(new Review(
                        3,
                        List.of(new Review.ReviewList("green", "Green", "Score 80 to 100", List.of(row))),
                        NO_DUPLICATES,
                        NO_REJECTED,
                        List.of(),
                        0,
                        0));
        given(companies.namesOf(Set.of("company-1"))).willReturn(Map.of("company-1", "Gelbe Post AG"));

        assertThat(mvc.get().uri("/api/review")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"lists": [{"key": "green", "rows": [{"id": "v1", "company": "Gelbe Post AG"}]},
                           {"key": "duplicates"}, {"key": "rejected"}]}""");
    }

    @Test
    void review_pairOfRenamedCompany_namesTheRecordInTheRowAndTheSitesNameInTheOriginal() {
        Vacancy original = VacancyFixture.create().rated(Band.GREEN, 3).build();
        Vacancy later = VacancyFixture.create()
                .withId("v2")
                .withExternalId("b1")
                .fetched()
                .build();
        given(review.review())
                .willReturn(new Review(
                        3,
                        List.of(),
                        new Review.Duplicates(
                                "Possible duplicates",
                                "Texts differ too much",
                                0.9,
                                List.of(new Review.DuplicatePair(
                                        later, original, new DuplicateLink("v1", 0.74, DuplicateLink.Kind.DOUBTFUL)))),
                        NO_REJECTED,
                        List.of(),
                        0,
                        0));
        given(companies.namesOf(Set.of("company-1"))).willReturn(Map.of("company-1", "Gelbe Post AG"));

        assertThat(mvc.get().uri("/api/review")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"lists": [{"key": "duplicates",
                            "rows": [{"id": "v2", "company": "Gelbe Post AG",
                                      "duplicate": {"id": "v1", "company": "Example AG"}}]},
                           {"key": "rejected"}]}""");
    }

    @Test
    void review_doubtfulPair_isARowOfThePossibleDuplicatesWithTheOriginal() {
        Vacancy original = VacancyFixture.create()
                .withSource("swissdevjobs")
                .rated(Band.GREEN, 3)
                .build();
        Vacancy later = VacancyFixture.create()
                .withId("v2")
                .withExternalId("b1")
                .fetched()
                .build();
        DuplicateLink link = new DuplicateLink("v1", 0.74, DuplicateLink.Kind.DOUBTFUL);
        given(review.review())
                .willReturn(new Review(
                        3,
                        List.of(),
                        new Review.Duplicates(
                                "Possible duplicates",
                                "Texts differ too much",
                                0.9,
                                List.of(new Review.DuplicatePair(later, original, link))),
                        NO_REJECTED,
                        List.of(),
                        0,
                        0));

        assertThat(mvc.get().uri("/api/review")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"lists": [{"key": "duplicates", "name": "Possible duplicates", "count": 1,
                            "rows": [{"id": "v2", "role": "Senior Software Engineer", "plus": [], "minus": [],
                                      "duplicate": {"id": "v1", "role": "Senior Software Engineer",
                                                    "company": "Example AG", "city": "Bern", "status": "new",
                                                    "sources": [{"source": "swissdevjobs", "externalId": "a1"}],
                                                    "similarity": 0.74}}]},
                           {"key": "rejected", "count": 0}],
                 "dedupThreshold": 0.9}""");
    }

    @Test
    void review_pairOfLocatedAndRemoteVacancies_carriesThePlacesOfBoth() {
        Vacancy original =
                VacancyFixture.create().withCity("Remote").rated(Band.GREEN, 3).build();
        Vacancy later = VacancyFixture.create()
                .withId("v2")
                .withExternalId("b1")
                .withCity("Zug")
                .withPlaceIds(PlaceFixture.ZUG)
                .fetched()
                .build();
        DuplicateLink link = new DuplicateLink("v1", 0.74, DuplicateLink.Kind.DOUBTFUL);
        given(review.review())
                .willReturn(new Review(
                        3,
                        List.of(),
                        new Review.Duplicates(
                                "Possible duplicates",
                                "Texts differ too much",
                                0.9,
                                List.of(new Review.DuplicatePair(later, original, link))),
                        NO_REJECTED,
                        List.of(),
                        0,
                        0));
        given(places.placesOf(List.of(
                        new VacancyCity("v2", "Zug", List.of(PlaceFixture.ZUG)),
                        new VacancyCity("v1", "Remote", List.of()))))
                .willReturn(Map.of(
                        "v2",
                                new CityPlaces.Located(List.of(new CityPlaces.PlacePath(
                                        PlaceFixture.city().build(),
                                        List.of(
                                                PlaceFixture.country().build(),
                                                PlaceFixture.region().build())))),
                        "v1", new CityPlaces.Remote("remote")));

        assertThat(mvc.get().uri("/api/review")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"lists": [{"key": "duplicates",
                            "rows": [{"id": "v2", "remoteSpelling": null,
                                      "places": [{"id": "place-zug", "name": "Zug", "code": null,
                                                  "path": ["Switzerland", "Zug", "Zug"]}],
                                      "duplicate": {"id": "v1", "places": [], "remoteSpelling": "remote"}}]},
                           {"key": "rejected", "count": 0}]}""");
    }

    @Test
    void review_pairInCitiesThatGetNoPlace_carriesTheKeysOfTheirSpellings() {
        Vacancy original = VacancyFixture.create()
                .withCity("Opportunity")
                .rated(Band.GREEN, 3)
                .build();
        Vacancy later = VacancyFixture.create()
                .withId("v2")
                .withExternalId("b1")
                .withCity("Mon")
                .fetched()
                .build();
        DuplicateLink link = new DuplicateLink("v1", 0.74, DuplicateLink.Kind.DOUBTFUL);
        given(review.review())
                .willReturn(new Review(
                        3,
                        List.of(),
                        new Review.Duplicates(
                                "Possible duplicates",
                                "Texts differ too much",
                                0.9,
                                List.of(new Review.DuplicatePair(later, original, link))),
                        NO_REJECTED,
                        List.of(),
                        0,
                        0));
        given(places.placesOf(List.of(
                        new VacancyCity("v2", "Mon", List.of()), new VacancyCity("v1", "Opportunity", List.of()))))
                .willReturn(Map.of("v2", new CityPlaces.NoPlace("mon"), "v1", new CityPlaces.NoPlace("opportunity")));

        assertThat(mvc.get().uri("/api/review")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"lists": [{"key": "duplicates",
                            "rows": [{"id": "v2", "places": [], "remoteSpelling": null, "noPlaceSpelling": "mon",
                                      "duplicate": {"id": "v1", "places": [], "remoteSpelling": null,
                                                    "noPlaceSpelling": "opportunity"}}]},
                           {"key": "rejected", "count": 0}]}""");
    }

    @Test
    void review_rejectedLately_isARowOfTheRejectedWithItsReasonAndTime() {
        Vacancy rejected = VacancyFixture.create()
                .decided(VacancyStatus.REJECTED)
                .withRejectReason("minus_2", "Consulting")
                .build();
        given(review.review())
                .willReturn(new Review(
                        3,
                        List.of(),
                        NO_DUPLICATES,
                        new Review.ReviewList(
                                "rejected",
                                "Rejected",
                                "Turned down lately",
                                List.of(new Review.ReviewRow(
                                        rejected, null, List.of(), List.of(), List.of(), List.of()))),
                        List.of(),
                        0,
                        0));

        assertThat(mvc.get().uri("/api/review")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"lists": [{"key": "duplicates", "count": 0},
                           {"key": "rejected", "name": "Rejected", "count": 1,
                            "rows": [{"id": "v1", "group": "yellow",
                                      "rejection": {"reason": "minus_2", "label": "Consulting",
                                                    "at": "2026-11-14T08:00:00Z", "prepared": false}}]}]}""");
    }
}
