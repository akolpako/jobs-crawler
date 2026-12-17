package io.github.akolpako.jobscrawler.adapter.in.rest.config.source;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ProblemAssert;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestSliceTest;
import io.github.akolpako.jobscrawler.application.fake.FakeVacancySource;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectionInProgressException;
import io.github.akolpako.jobscrawler.application.port.in.config.ConfigureUseCase;
import io.github.akolpako.jobscrawler.application.port.in.config.RemoveSourceUseCase;
import io.github.akolpako.jobscrawler.application.port.in.config.ResetSourceLimitsUseCase;
import io.github.akolpako.jobscrawler.application.port.in.config.SourceOverview;
import io.github.akolpako.jobscrawler.application.port.in.config.SourceWithoutAdapterException;
import io.github.akolpako.jobscrawler.application.port.in.config.UnknownSourceException;
import io.github.akolpako.jobscrawler.application.port.in.shared.RequestRefusal;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceBadge;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.config.SourceLocation;
import io.github.akolpako.jobscrawler.domain.fixture.SourceConfigFixture;
import io.github.akolpako.jobscrawler.domain.place.PlaceRefusal;
import io.github.akolpako.jobscrawler.domain.run.NextRun;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@RestSliceTest
class SourceControllerTest {

    private static final SourceConfig JOBSCH = SourceConfigFixture.create()
            .withKeywords("java", "kotlin")
            .withLocations("Bern")
            .withMinIntervalMinutes(90)
            .withRequestsPerDay(400)
            .withVersion(3L)
            .build();
    private static final SourceOverview OVERVIEW = new SourceOverview(
            JOBSCH,
            new SourceBadge("jobs.ch", "J", "#e30613"),
            Set.of("CH"),
            URI.create("https://www.example.com/terms"),
            40,
            new NextRun.Interval(Instant.parse("2026-11-15T10:30:00Z")),
            null,
            17);
    private static final Instant RESET_AT = Instant.parse("2026-12-02T14:05:00Z");
    private static final String JOBSCH_AS_UI_SENDS_IT = """
            {"id": "jobsch", "enabled": true,
             "keywords": ["java", "kotlin"], "locations": [{"query": "Bern", "placeId": null}],
             "limits": {"requestsPerDay": 400, "minIntervalMinutes": 90, "pagesPerQuery": 30, "textsPerRun": 100,
                        "pauseMs": 1000},
             "version": 3}""";
    private static final String OVERVIEW_JSON = JOBSCH_AS_UI_SENDS_IT.replace("\"version\": 3", """
            "cardCheck": false, "adapter": true, "badge": {"name": "jobs.ch", "letter": "J", "color": "#e30613"}, "countries": ["CH"],
            "termsUrl": "https://www.example.com/terms",
            "requestsToday": 40,
            "nextRunAt": "2026-11-15T10:30:00Z", "nextRunReason": "interval", "blockedInARow": null, "blockedSearchPage": null,
            "limitsResetAt": null, "textsWaiting": 17, "version": 3""");

    @Autowired
    private MockMvcTester mvc;

    private static String withLocations(String locations) {
        return JOBSCH_AS_UI_SENDS_IT.replace("[{\"query\": \"Bern\", \"placeId\": null}]", locations);
    }

    private static String withCardCheck(boolean on) {
        return JOBSCH_AS_UI_SENDS_IT.replace("\"version\": 3", "\"cardCheck\": " + on + ", \"version\": 3");
    }

    private static SourceOverview checkingCards() {
        return new SourceOverview(JOBSCH.withCardCheck(true), null, Set.of(), null, 0, null, null, 0);
    }

    private static SourceConfig jobschIn(SourceLocation location) {
        return SourceConfigFixture.create()
                .withKeywords("java", "kotlin")
                .withLocations(location)
                .withMinIntervalMinutes(90)
                .withRequestsPerDay(400)
                .withVersion(3L)
                .build();
    }

    @Autowired
    private ConfigureUseCase configure;

    @Autowired
    private ResetSourceLimitsUseCase limits;

    @Autowired
    private RemoveSourceUseCase removal;

    @Test
    void resetLimits_known_returnsSourceWithResetTime() {
        given(limits.resetLimits("jobsch"))
                .willReturn(new SourceOverview(JOBSCH, null, Set.of(), null, 0, null, RESET_AT, 0));

        assertThat(mvc.post().uri("/api/sources/jobsch/reset-limits"))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("""
                        {"id": "jobsch", "requestsToday": 0, "nextRunAt": null, "nextRunReason": null,
                         "limitsResetAt": "2026-12-02T14:05:00Z", "version": 3}""");
    }

    @Test
    void resetLimits_unknownSource_returnsBadRequest() {
        given(limits.resetLimits("gone")).willThrow(new UnknownSourceException("gone"));

        ProblemAssert.assertThat(mvc.post().uri("/api/sources/gone/reset-limits"))
                .isProblem(HttpStatus.BAD_REQUEST, "Unknown source 'gone'");
    }

    @Test
    void resetLimits_sourceWithoutAdapter_returnsBadRequest() {
        SourceWithoutAdapterException refusal = new SourceWithoutAdapterException("indeed");
        given(limits.resetLimits("indeed")).willThrow(refusal);

        ProblemAssert.assertThat(mvc.post().uri("/api/sources/indeed/reset-limits"))
                .isProblem(HttpStatus.BAD_REQUEST, refusal.getMessage());
    }

    @Test
    void resetLimits_collectionRunning_returnsConflictWithRunIds() {
        given(limits.resetLimits("jobsch")).willThrow(new CollectionInProgressException(List.of("run-1")));

        MvcTestResult result =
                mvc.post().uri("/api/sources/jobsch/reset-limits").exchange();

        ProblemAssert.assertThat(result).isProblem(HttpStatus.CONFLICT, "A collection is already running: runs run-1");
        assertThat(result).bodyJson().isLenientlyEqualTo("""
                {"runIds": ["run-1"]}""");
    }

    @Test
    void delete_withVersion_removesItAndReturnsNoContent() {
        assertThat(mvc.delete().uri("/api/sources/indeed?version=3")).hasStatus(HttpStatus.NO_CONTENT);

        verify(removal).remove("indeed", 3);
    }

    @Test
    void delete_noVersion_returnsBadRequestAndRemovesNothing() {
        assertThat(mvc.delete().uri("/api/sources/indeed")).hasStatus(HttpStatus.BAD_REQUEST);

        verify(removal, never()).remove(any(), anyLong());
    }

    @Test
    void delete_unknownSource_returnsNotFound() {
        willThrow(new UnknownSourceException("gone")).given(removal).remove("gone", 3);

        ProblemAssert.assertThat(mvc.delete().uri("/api/sources/gone?version=3"))
                .isProblem(HttpStatus.NOT_FOUND, "No source gone");
    }

    @Test
    void delete_refusedByTheState_returnsConflict() {
        willThrow(new IllegalTransitionException(RequestRefusal.COLLECTION_IN_PROGRESS.with("run-1")))
                .given(removal)
                .remove("jobsch", 3);

        ProblemAssert.assertThat(mvc.delete().uri("/api/sources/jobsch?version=3"))
                .isProblem(HttpStatus.CONFLICT, "A collection is already running: runs run-1");
    }

    @Test
    void delete_staleVersion_returnsConflict() {
        willThrow(new ConcurrentUpdateException(StoreRefusal.SOURCE_CHANGED.with("indeed")))
                .given(removal)
                .remove("indeed", 2);

        ProblemAssert.assertThat(mvc.delete().uri("/api/sources/indeed?version=2"))
                .isProblem(HttpStatus.CONFLICT, "Source config indeed changed since it was read, or is gone");
    }

    @Test
    void list_configuredSources_returnsThem() {
        given(configure.sources()).willReturn(List.of(OVERVIEW));

        assertThat(mvc.get().uri("/api/sources")).hasStatusOk().bodyJson().isStrictlyEqualTo("[" + OVERVIEW_JSON + "]");
    }

    @Test
    void list_sourceWithoutAdapter_saysSoWithoutBadge() {
        given(configure.sources())
                .willReturn(List.of(new SourceOverview(JOBSCH, null, Set.of(), null, 0, null, null, 153)));

        assertThat(mvc.get().uri("/api/sources")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                [{"id": "jobsch", "adapter": false, "badge": null, "termsUrl": null, "requestsToday": 0, "nextRunAt": null,
                  "textsWaiting": 153}]""");
    }

    @Test
    void list_sourceCoolingDown_saysBlockedWithTheBlocksInARow() {
        given(configure.sources())
                .willReturn(List.of(new SourceOverview(
                        JOBSCH,
                        null,
                        Set.of(),
                        null,
                        3,
                        new NextRun.Blocked(Instant.parse("2026-11-16T03:10:00Z"), 2, 3),
                        null,
                        0)));

        assertThat(mvc.get().uri("/api/sources")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                [{"id": "jobsch", "nextRunAt": "2026-11-16T03:10:00Z", "nextRunReason": "blocked",
                  "blockedInARow": 2, "blockedSearchPage": 3}]""");
    }

    @Test
    void put_validConfig_savesItUnderIdFromUrl() {
        mvc.put()
                .uri("/api/sources/jobsch")
                .contentType(MediaType.APPLICATION_JSON)
                .content(JOBSCH_AS_UI_SENDS_IT.replace("\"id\": \"jobsch\"", "\"id\": \"linkedin\""))
                .exchange();

        verify(configure).saveSource(JOBSCH);
    }

    @Test
    void put_validConfig_returnsItAsStored() {
        given(configure.sources()).willReturn(List.of(OVERVIEW));

        assertThat(mvc.put()
                        .uri("/api/sources/jobsch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JOBSCH_AS_UI_SENDS_IT))
                .hasStatusOk()
                .bodyJson()
                .isStrictlyEqualTo(OVERVIEW_JSON);
    }

    @Test
    void put_cardCheckOn_savesItOn() {
        mvc.put()
                .uri("/api/sources/jobsch")
                .contentType(MediaType.APPLICATION_JSON)
                .content(withCardCheck(true))
                .exchange();

        verify(configure).saveSource(JOBSCH.withCardCheck(true));
    }

    @Test
    void put_cardCheckOff_switchesItOff() {
        given(configure.sources()).willReturn(List.of(checkingCards()));

        mvc.put()
                .uri("/api/sources/jobsch")
                .contentType(MediaType.APPLICATION_JSON)
                .content(withCardCheck(false))
                .exchange();

        verify(configure).saveSource(JOBSCH);
    }

    @Test
    void put_noCardCheck_keepsTheStoredOne() {
        given(configure.sources()).willReturn(List.of(checkingCards()));

        mvc.put()
                .uri("/api/sources/jobsch")
                .contentType(MediaType.APPLICATION_JSON)
                .content(JOBSCH_AS_UI_SENDS_IT)
                .exchange();

        verify(configure).saveSource(JOBSCH.withCardCheck(true));
    }

    @Test
    void list_sourceCheckingCards_saysSo() {
        given(configure.sources()).willReturn(List.of(checkingCards()));

        assertThat(mvc.get().uri("/api/sources")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                [{"id": "jobsch", "cardCheck": true}]""");
    }

    @Test
    void put_noVersion_returnsBadRequest() {
        ProblemAssert.assertThat(mvc.put()
                        .uri("/api/sources/jobsch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JOBSCH_AS_UI_SENDS_IT.replace(",\n \"version\": 3", "")))
                .isProblem(HttpStatus.BAD_REQUEST, "version is required");
    }

    @Test
    void put_staleVersion_returnsConflict() {
        willThrow(new ConcurrentUpdateException(StoreRefusal.SOURCE_CHANGED.with("jobs.ch")))
                .given(configure)
                .saveSource(JOBSCH);

        ProblemAssert.assertThat(mvc.put()
                        .uri("/api/sources/jobsch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JOBSCH_AS_UI_SENDS_IT))
                .isProblem(HttpStatus.CONFLICT, "Source config jobs.ch changed since it was read, or is gone");
    }

    @Test
    void put_noLocations_savesSearchesWithoutLocation() {
        mvc.put()
                .uri("/api/sources/jobsch")
                .contentType(MediaType.APPLICATION_JSON)
                .content(withLocations("[]"))
                .exchange();

        verify(configure)
                .saveSource(SourceConfigFixture.create()
                        .withKeywords("java", "kotlin")
                        .withMinIntervalMinutes(90)
                        .withRequestsPerDay(400)
                        .withVersion(3L)
                        .build());
    }

    @Test
    void put_placeChosenWithoutQuery_savesItNamedAfterThePlace() {
        given(configure.locationAt("place-ch")).willReturn(new SourceLocation("Switzerland", "place-ch"));

        mvc.put()
                .uri("/api/sources/jobsch")
                .contentType(MediaType.APPLICATION_JSON)
                .content(withLocations("[{\"placeId\": \"place-ch\"}]"))
                .exchange();

        verify(configure).saveSource(jobschIn(new SourceLocation("Switzerland", "place-ch")));
    }

    @Test
    void put_linkedLocationWithQuery_keepsItsQuery() {
        mvc.put()
                .uri("/api/sources/jobsch")
                .contentType(MediaType.APPLICATION_JSON)
                .content(withLocations("[{\"query\": \"Zurich\", \"placeId\": \"place-zurich\"}]"))
                .exchange();

        verify(configure).saveSource(jobschIn(new SourceLocation("Zurich", "place-zurich")));
    }

    @Test
    void put_linkedLocation_returnsItWithItsPlace() {
        given(configure.sources())
                .willReturn(List.of(new SourceOverview(
                        jobschIn(new SourceLocation("Zurich", "place-zurich")),
                        null,
                        Set.of(),
                        null,
                        0,
                        null,
                        null,
                        0)));

        assertThat(mvc.put()
                        .uri("/api/sources/jobsch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(withLocations("[{\"query\": \"Zurich\", \"placeId\": \"place-zurich\"}]")))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("""
                        {"locations": [{"query": "Zurich", "placeId": "place-zurich"}]}""");
    }

    @Test
    void put_unknownPlace_returnsBadRequest() {
        willThrow(new InvalidValueException(PlaceRefusal.UNKNOWN_PLACE.with("place-gone")))
                .given(configure)
                .locationAt("place-gone");

        ProblemAssert.assertThat(mvc.put()
                        .uri("/api/sources/jobsch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(withLocations("[{\"placeId\": \"place-gone\"}]")))
                .isProblem(HttpStatus.BAD_REQUEST, "Invalid source config: No place place-gone");
    }

    @Test
    void put_locationTheSiteRefuses_returnsBadRequestWithItsReason() {
        given(configure.saveSource(jobschIn(SourceLocation.of("Atlantis"))))
                .willThrow(new InvalidValueException(FakeVacancySource.refusal("Atlantis")));

        ProblemAssert.assertThat(mvc.put()
                        .uri("/api/sources/jobsch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(withLocations("[{\"query\": \"Atlantis\"}]")))
                .isProblem(HttpStatus.BAD_REQUEST, "No place Atlantis");
    }

    @Test
    void put_locationWithoutQueryAndPlace_returnsBadRequest() {
        ProblemAssert.assertThat(mvc.put()
                        .uri("/api/sources/jobsch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(withLocations("[{}]")))
                .isProblem(HttpStatus.BAD_REQUEST, "locations[] needs a query or a placeId");
    }

    @Test
    void put_sameKeywordTwice_returnsBadRequest() {
        ProblemAssert.assertThat(mvc.put()
                        .uri("/api/sources/jobsch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JOBSCH_AS_UI_SENDS_IT.replace("\"kotlin\"", "\"Java\"")))
                .isProblem(HttpStatus.BAD_REQUEST, "Invalid source config: keywords has 'Java' twice");
    }

    @Test
    void put_blankLocation_returnsBadRequest() {
        ProblemAssert.assertThat(mvc.put()
                        .uri("/api/sources/jobsch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(withLocations("[{\"query\": \" \"}]")))
                .isProblem(HttpStatus.BAD_REQUEST, "Invalid source config: locations[].query must not be blank");
    }

    @Test
    void put_noLocationsField_returnsBadRequest() {
        ProblemAssert.assertThat(mvc.put()
                        .uri("/api/sources/jobsch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JOBSCH_AS_UI_SENDS_IT.replace(
                                " \"locations\": [{\"query\": \"Bern\", \"placeId\": null}],", "")))
                .isProblem(HttpStatus.BAD_REQUEST, "locations is required");
    }

    @Test
    void put_sourceWithoutAdapter_returnsBadRequest() {
        willThrow(new SourceWithoutAdapterException("jobsch")).given(configure).saveSource(JOBSCH);

        ProblemAssert.assertThat(mvc.put()
                        .uri("/api/sources/jobsch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JOBSCH_AS_UI_SENDS_IT))
                .isProblem(HttpStatus.BAD_REQUEST, "Source 'jobsch' has no adapter in this server");
    }

    @Test
    void put_noMinInterval_returnsBadRequest() {
        ProblemAssert.assertThat(mvc.put()
                        .uri("/api/sources/jobsch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JOBSCH_AS_UI_SENDS_IT.replace("\"minIntervalMinutes\": 90, ", "")))
                .isProblem(HttpStatus.BAD_REQUEST, "limits.minIntervalMinutes is required");
    }

    @Test
    void put_noRequestsPerDay_returnsBadRequest() {
        ProblemAssert.assertThat(mvc.put()
                        .uri("/api/sources/jobsch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JOBSCH_AS_UI_SENDS_IT.replace("\"requestsPerDay\": 400, ", "")))
                .isProblem(HttpStatus.BAD_REQUEST, "limits.requestsPerDay is required");
    }

    @Test
    void put_noRequestsPerDay_savesNothing() {
        mvc.put()
                .uri("/api/sources/jobsch")
                .contentType(MediaType.APPLICATION_JSON)
                .content(JOBSCH_AS_UI_SENDS_IT.replace("\"requestsPerDay\": 400, ", ""))
                .exchange();

        verify(configure, never()).saveSource(any());
    }

    @Test
    void put_zeroRequestsPerDay_returnsBadRequest() {
        ProblemAssert.assertThat(mvc.put()
                        .uri("/api/sources/jobsch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JOBSCH_AS_UI_SENDS_IT.replace("\"requestsPerDay\": 400", "\"requestsPerDay\": 0")))
                .isProblem(HttpStatus.BAD_REQUEST, "Invalid source config: requestsPerDay must be at least 1");
    }

    @Test
    void put_negativeMinInterval_returnsBadRequest() {
        ProblemAssert.assertThat(mvc.put()
                        .uri("/api/sources/jobsch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JOBSCH_AS_UI_SENDS_IT.replace(
                                "\"minIntervalMinutes\": 90", "\"minIntervalMinutes\": -1")))
                .isProblem(HttpStatus.BAD_REQUEST, "Invalid source config: minIntervalMinutes must not be negative");
    }

    @Test
    void put_unknownSource_returnsNotFound() {
        willThrow(new UnknownSourceException("indeed"))
                .given(configure)
                .saveSource(SourceConfigFixture.create()
                        .withId("indeed")
                        .withKeywords("java", "kotlin")
                        .withLocations("Bern")
                        .withMinIntervalMinutes(90)
                        .withRequestsPerDay(400)
                        .withVersion(3L)
                        .build());

        ProblemAssert.assertThat(mvc.put()
                        .uri("/api/sources/indeed")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(JOBSCH_AS_UI_SENDS_IT))
                .isProblem(HttpStatus.NOT_FOUND, "No source indeed");
    }

    @Test
    void put_invalidLimits_returnsBadRequest() {
        ProblemAssert.assertThat(mvc.put()
                        .uri("/api/sources/jobsch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                {"enabled": true, "keywords": [], "locations": [], "limits": {"pagesPerQuery": 0, "textsPerRun": 100, "pauseMs": 1000,
                 "minIntervalMinutes": 60, "requestsPerDay": 400}, "version": 3}"""))
                .isProblem(
                        HttpStatus.BAD_REQUEST,
                        "Invalid source config: pagesPerQuery and textsPerRun must be positive, pauseMs must not be negative");
    }

    @Test
    void put_missingEnabled_returnsBadRequest() {
        ProblemAssert.assertThat(mvc.put()
                        .uri("/api/sources/jobsch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                {"keywords": [], "locations": [], "limits": {"pagesPerQuery": 30, "textsPerRun": 100, "pauseMs": 1000}}"""))
                .isProblem(HttpStatus.BAD_REQUEST, "enabled is required");
    }

    @Test
    void put_malformedJson_returnsBadRequest() {
        ProblemAssert.assertThat(mvc.put()
                        .uri("/api/sources/jobsch")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{"))
                .isProblem(HttpStatus.BAD_REQUEST, "Failed to read request");
    }
}
