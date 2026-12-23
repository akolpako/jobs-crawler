package io.github.akolpako.jobscrawler.adapter.in.rest.place;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ProblemAssert;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestSliceTest;
import io.github.akolpako.jobscrawler.application.port.in.place.FoundPlace;
import io.github.akolpako.jobscrawler.application.port.in.place.KnownMatch;
import io.github.akolpako.jobscrawler.application.port.in.place.ManagePlacesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.NewPlace;
import io.github.akolpako.jobscrawler.application.port.in.place.PlaceAnswer;
import io.github.akolpako.jobscrawler.application.port.in.place.PlaceEdit;
import io.github.akolpako.jobscrawler.application.port.in.place.PlaceEntry;
import io.github.akolpako.jobscrawler.application.port.in.place.PlaceOverview;
import io.github.akolpako.jobscrawler.application.port.in.place.PlaceSearch;
import io.github.akolpako.jobscrawler.application.port.in.place.QueryPlacesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.SearchPlacesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingEntry;
import io.github.akolpako.jobscrawler.application.port.in.place.TownFilesUseCase;
import io.github.akolpako.jobscrawler.application.port.in.place.UnknownPlaceException;
import io.github.akolpako.jobscrawler.application.port.in.place.UnknownSpellingException;
import io.github.akolpako.jobscrawler.application.port.out.place.DuplicatePlaceException;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceAliasFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.place.PlaceHolds;
import io.github.akolpako.jobscrawler.domain.place.PlaceKind;
import io.github.akolpako.jobscrawler.domain.place.PlaceRefusal;
import io.github.akolpako.jobscrawler.domain.place.PlaceStep;
import io.github.akolpako.jobscrawler.domain.place.TownFile;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

@RestSliceTest
class PlaceControllerTest {

    private static final Instant NOW = Instant.parse("2026-11-24T08:00:00Z");

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private QueryPlacesUseCase query;

    @Autowired
    private ManagePlacesUseCase manage;

    @Autowired
    private SearchPlacesUseCase search;

    @Autowired
    private TownFilesUseCase towns;

    private MockMvcTester.MockMvcRequestBuilder resolve(String body) {
        return mvc.post()
                .uri("/api/places/resolve")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    @Test
    void places_tree_returnsEachPlaceWithItsSpellingsWhatHoldsItAndTheTownsOfACountry() {
        given(query.overview())
                .willReturn(new PlaceOverview(List.of(
                        new PlaceEntry(
                                PlaceFixture.country().build(),
                                List.of(),
                                new PlaceHolds(false, false, true, List.of("LinkedIn")),
                                new TownFile.State.Ready(NOW, 13200, false)),
                        new PlaceEntry(
                                PlaceFixture.city().build(),
                                List.of(PlaceAliasFixture.create()
                                        .withRaw("Kanton Zug")
                                        .resolved(PlaceFixture.ZUG)
                                        .build()),
                                new PlaceHolds(true, true, false, List.of()),
                                null))));

        assertThat(mvc.get().uri("/api/places")).hasStatusOk().bodyJson().isStrictlyEqualTo("""
                {"places": [{"place": {"id": "place-ch", "kind": "country", "name": "Switzerland", "code": "CH",
                                       "parentId": null, "possibleDuplicateOf": null, "by": "agent",
                                       "createdAt": "2026-11-20T08:00:00Z", "version": 0},
                             "spellings": [],
                             "heldBy": {"vacancies": false, "spellings": false, "places": true,
                                        "sources": ["LinkedIn"]},
                             "towns": {"state": "ready", "at": "2026-11-24T08:00:00Z", "count": 13200,
                                       "reason": null}},
                            {"place": {"id": "place-zug", "kind": "city", "name": "Zug", "code": null,
                                       "parentId": "place-ch-zg", "possibleDuplicateOf": null, "by": "agent",
                                       "createdAt": "2026-11-20T08:00:00Z", "version": 0},
                             "spellings": [{"key": "kanton zug", "raw": "Kanton Zug", "state": "resolved",
                                            "placeIds": ["place-zug"], "by": "agent",
                                            "at": "2026-11-20T08:00:00Z"}],
                             "heldBy": {"vacancies": true, "spellings": true, "places": false, "sources": []},
                             "towns": null}]}""");
    }

    @Test
    void places_countryFailedToDownload_saysWhy() {
        given(query.overview())
                .willReturn(new PlaceOverview(List.of(new PlaceEntry(
                        PlaceFixture.country().build(),
                        List.of(),
                        new PlaceHolds(false, false, false, List.of()),
                        new TownFile.State.Failed(NOW, "download.geonames.org answered 503")))));

        assertThat(mvc.get().uri("/api/places")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"places": [{"towns": {"state": "failed", "at": "2026-11-24T08:00:00Z", "count": null,
                                       "reason": "download.geonames.org answered 503"}}]}""");
    }

    @Test
    void search_found_returnsKnownPlacesAndWhatTheServerKnowsWithThePathToStoreIt() {
        given(search.search("Luc", Set.of()))
                .willReturn(new PlaceSearch(
                        List.of(new KnownMatch(
                                PlaceFixture.city().withName("Luzern").build(), "Lucerne")),
                        List.of(new FoundPlace(
                                PlaceKind.CITY,
                                false,
                                "Lucens",
                                null,
                                null,
                                "Vaud",
                                "CH",
                                List.of(
                                        PlaceStep.country("CH"),
                                        PlaceStep.region("CH-VD", "Vaud"),
                                        PlaceStep.city("Lucens")),
                                List.of(new NewPlace(PlaceKind.REGION, "Vaud", "CH-VD")))),
                        3));

        assertThat(mvc.get().uri("/api/places/search?q=Luc"))
                .hasStatusOk()
                .bodyJson()
                .isStrictlyEqualTo("""
                {"known": [{"id": "place-zug", "matched": "Lucerne"}],
                 "found": [{"kind": "city", "name": "Lucens", "code": null, "matched": null, "region": "Vaud",
                            "country": "CH", "countryName": "Switzerland",
                            "path": [{"id": null, "kind": "country", "code": "CH", "name": null},
                                     {"id": null, "kind": "region", "code": "CH-VD", "name": "Vaud"},
                                     {"id": null, "kind": "city", "code": null, "name": "Lucens"}],
                            "adds": [{"kind": "region", "name": "Vaud", "code": "CH-VD"}],
                            "newCountry": false}],
                 "more": 3}""");
    }

    @Test
    void search_cityAndItsRegionInANewCountry_isOneLineThatSaysTheCountryIsNew() {
        given(search.search("Lux", Set.of(PlaceKind.CITY, PlaceKind.REGION)))
                .willReturn(new PlaceSearch(
                        List.of(),
                        List.of(new FoundPlace(
                                PlaceKind.CITY,
                                true,
                                "Luxembourg",
                                "LU-LU",
                                null,
                                null,
                                "LU",
                                List.of(
                                        PlaceStep.country("LU"),
                                        PlaceStep.region("LU-LU", "Luxembourg"),
                                        PlaceStep.city("Luxembourg")),
                                List.of(new NewPlace(PlaceKind.COUNTRY, "Luxembourg", "LU")))),
                        0));

        assertThat(mvc.get().uri("/api/places/search?q=Lux&kinds=city,region"))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("""
                        {"found": [{"kind": "city_and_region", "code": "LU-LU", "newCountry": true}]}""");
    }

    @Test
    void search_unknownKind_isRefused() {
        ProblemAssert.assertThat(mvc.get().uri("/api/places/search?q=Luc&kinds=town"))
                .isProblem(HttpStatus.BAD_REQUEST, "Unknown kind 'town'");
    }

    @Test
    void search_noLetter_isRefused() {
        given(search.search("1", Set.of())).willThrow(new InvalidValueException(PlaceRefusal.EMPTY_SEARCH.with()));

        ProblemAssert.assertThat(mvc.get().uri("/api/places/search?q=1"))
                .isProblem(HttpStatus.BAD_REQUEST, "Type a letter of the name of a place");
    }

    @Test
    void delete_placeReadWithItsVersion_answersNoContent() {
        assertThat(mvc.delete().uri("/api/places/place-zug?version=4")).hasStatus(HttpStatus.NO_CONTENT);

        verify(manage).delete(PlaceFixture.ZUG, 4L);
    }

    @Test
    void delete_somethingHoldsIt_answersConflictWithWhat() {
        willThrow(new IllegalTransitionException(PlaceRefusal.USED.with("Switzerland", "LinkedIn")))
                .given(manage)
                .delete(PlaceFixture.SWITZERLAND, 0L);

        ProblemAssert.assertThat(mvc.delete().uri("/api/places/place-ch?version=0"))
                .isProblem(HttpStatus.CONFLICT, "Switzerland is used by a location of LinkedIn.");
    }

    @Test
    void delete_unknownPlace_answersNotFound() {
        willThrow(new UnknownPlaceException("place-gone")).given(manage).delete("place-gone", 0L);

        assertThat(mvc.delete().uri("/api/places/place-gone?version=0")).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void towns_country_startsTheDownload() {
        assertThat(mvc.post().uri("/api/places/place-ch/towns")).hasStatus(HttpStatus.ACCEPTED);

        verify(towns).download(PlaceFixture.SWITZERLAND);
    }

    @Test
    void towns_downloadingAlready_answersConflict() {
        willThrow(new IllegalTransitionException(PlaceRefusal.TOWNS_DOWNLOADING.with("Switzerland")))
                .given(towns)
                .download(PlaceFixture.SWITZERLAND);

        ProblemAssert.assertThat(mvc.post().uri("/api/places/place-ch/towns"))
                .isProblem(HttpStatus.CONFLICT, "The towns of Switzerland are downloading already");
    }

    @Test
    void unresolved_spellings_returnsThemWithAnExample() {
        given(query.unresolved())
                .willReturn(List.of(new SpellingEntry(
                        PlaceAliasFixture.create().withRaw("Buchs").ambiguous().build(),
                        2L,
                        VacancyFixture.create().withCity("Buchs").build())));

        assertThat(mvc.get().uri("/api/places/unresolved"))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("""
                [{"spelling": {"key": "buchs", "state": "ambiguous"}, "vacancies": 2,
                  "example": {"id": "v1", "role": "Senior Software Engineer", "company": "Example AG"}}]""");
    }

    @Test
    void resolve_paths_marksTheSpellingAsTheUser() {
        given(manage.resolve(
                        "cham",
                        new PlaceAnswer.Located(List.of(
                                List.of(
                                        PlaceStep.country("CH"),
                                        PlaceStep.region("CH-ZG", "Zug"),
                                        PlaceStep.city("Cham")),
                                List.of(PlaceStep.known(PlaceFixture.ZUG)))),
                        Actor.USER))
                .willReturn(PlaceAliasFixture.create()
                        .withRaw("Cham")
                        .resolved("place-cham", PlaceFixture.ZUG)
                        .build());

        assertThat(resolve("""
                {"key": "cham", "paths": [[{"kind": "country", "code": "CH"},
                                          {"kind": "region", "code": "CH-ZG", "name": "Zug"},
                                          {"kind": "city", "name": "Cham"}],
                                         [{"id": "place-zug"}]]}""")).hasStatusOk().bodyJson().isLenientlyEqualTo("""
                {"key": "cham", "state": "resolved", "placeIds": ["place-cham", "place-zug"]}""");
    }

    @Test
    void resolve_remote_marksTheSpellingRemote() {
        given(manage.resolve("home office", new PlaceAnswer.Remote(), Actor.USER))
                .willReturn(PlaceAliasFixture.create()
                        .withRaw("Home office")
                        .remote()
                        .build());

        assertThat(resolve("{\"key\": \"home office\", \"remote\": true}"))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("{\"state\": \"remote\"}");
    }

    @Test
    void resolve_remoteWithEmptyPaths_marksTheSpellingRemote() {
        given(manage.resolve("home office", new PlaceAnswer.Remote(), Actor.USER))
                .willReturn(PlaceAliasFixture.create()
                        .withRaw("Home office")
                        .remote()
                        .build());

        assertThat(resolve("{\"key\": \"home office\", \"remote\": true, \"paths\": []}"))
                .hasStatusOk();
    }

    @Test
    void resolve_noAnswer_isRefused() {
        ProblemAssert.assertThat(resolve("{\"key\": \"cham\", \"paths\": []}"))
                .isProblem(HttpStatus.BAD_REQUEST, "Give exactly one of paths, remote and noPlace");
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "\"remote\": true, \"paths\": [[{\"id\": \"place-zug\"}]]",
                "\"noPlace\": true, \"paths\": [[{\"id\": \"place-zug\"}]]",
                "\"noPlace\": true, \"remote\": true"
            })
    void resolve_severalAnswers_isRefused(String answers) {
        ProblemAssert.assertThat(resolve("{\"key\": \"cham\", " + answers + "}"))
                .isProblem(HttpStatus.BAD_REQUEST, "Give exactly one of paths, remote and noPlace");
        verifyNoInteractions(manage);
    }

    @Test
    void resolve_noPlace_marksTheSpellingAsTheUser() {
        given(manage.resolve("opportunity", new PlaceAnswer.NoPlace(), Actor.USER))
                .willReturn(PlaceAliasFixture.create()
                        .withRaw("Opportunity")
                        .noPlace()
                        .build());

        assertThat(resolve("{\"key\": \"opportunity\", \"noPlace\": true}"))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("{\"key\": \"opportunity\", \"state\": \"no_place\", \"by\": \"user\"}");
    }

    @Test
    void withoutPlace_spellings_returnsThemWithAnExample() {
        given(query.withoutPlace())
                .willReturn(List.of(new SpellingEntry(
                        PlaceAliasFixture.create()
                                .withRaw("Opportunity")
                                .noPlace()
                                .build(),
                        3L,
                        VacancyFixture.create().withCity("Opportunity").build())));

        assertThat(mvc.get().uri("/api/places/no-place"))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("""
                [{"spelling": {"key": "opportunity", "raw": "Opportunity", "state": "no_place"}, "vacancies": 3,
                  "example": {"id": "v1", "role": "Senior Software Engineer", "company": "Example AG"}}]""");
    }

    @Test
    void resolve_unknownKind_isRefused() {
        ProblemAssert.assertThat(
                        resolve("{\"key\": \"cham\", \"paths\": [[{\"kind\": \"canton\", \"code\": \"ZG\"}]]}"))
                .isProblem(HttpStatus.BAD_REQUEST, "Unknown kind 'canton'");
    }

    @Test
    void resolve_stepWithIdAndName_isRefused() {
        ProblemAssert.assertThat(resolve("{\"key\": \"cham\", \"paths\": [[{\"id\": \"p1\", \"name\": \"Cham\"}]]}"))
                .isProblem(HttpStatus.BAD_REQUEST, "Invalid path: A step by id has no code or name: p1");
    }

    @Test
    void resolve_wrongPath_answersBadRequest() {
        given(manage.resolve(anyString(), any(), any()))
                .willThrow(new InvalidValueException(PlaceRefusal.UNKNOWN_PLACE.with("p9")));

        ProblemAssert.assertThat(resolve("{\"key\": \"cham\", \"paths\": [[{\"id\": \"p9\"}]]}"))
                .isProblem(HttpStatus.BAD_REQUEST, "No place p9");
    }

    @Test
    void resolve_unknownSpelling_answersNotFound() {
        given(manage.resolve(anyString(), any(), any())).willThrow(new UnknownSpellingException("cham"));

        ProblemAssert.assertThat(resolve("{\"key\": \"cham\", \"remote\": true}"))
                .isProblem(HttpStatus.NOT_FOUND, "Unknown spelling 'cham'");
    }

    @Test
    void create_path_answersThePlaceMadeAsTheUser() {
        given(manage.create(List.of(PlaceStep.known(PlaceFixture.ZUG_REGION), PlaceStep.city("Cham")), Actor.USER))
                .willReturn(PlaceFixture.city()
                        .withId("place-cham")
                        .withName("Cham")
                        .withBy(Actor.USER)
                        .build());

        assertThat(mvc.post()
                        .uri("/api/places")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"path\": [{\"id\": \"place-ch-zg\"}, {\"kind\": \"city\", \"name\": \"Cham\"}]}"))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("""
                        {"id": "place-cham", "kind": "city", "name": "Cham", "parentId": "place-ch-zg", "by": "user",
                         "version": 0}""");
    }

    @Test
    void create_withoutPath_isRefused() {
        ProblemAssert.assertThat(mvc.post()
                        .uri("/api/places")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .isProblem(HttpStatus.BAD_REQUEST, "path is required");
        verifyNoInteractions(manage);
    }

    @Test
    void create_incompleteStep_isRefused() {
        ProblemAssert.assertThat(mvc.post()
                        .uri("/api/places")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"path\": [{\"kind\": \"region\", \"name\": \"Aargau\"}]}"))
                .isProblem(
                        HttpStatus.BAD_REQUEST,
                        "Invalid path: A step of a path is incomplete: a region needs its code");
    }

    @Test
    void create_wrongPath_answersBadRequest() {
        given(manage.create(any(), any())).willThrow(new InvalidValueException(PlaceRefusal.UNKNOWN_PLACE.with("p9")));

        ProblemAssert.assertThat(mvc.post()
                        .uri("/api/places")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"path\": [{\"id\": \"p9\"}]}"))
                .isProblem(HttpStatus.BAD_REQUEST, "No place p9");
    }

    @Test
    void patch_rename_editsThePlaceReadWithItsVersion() {
        given(manage.edit(PlaceFixture.ZUG, new PlaceEdit("Zug ZG", null, false), 4L))
                .willReturn(
                        PlaceFixture.city().withName("Zug ZG").withVersion(5L).build());

        assertThat(mvc.patch()
                        .uri("/api/places/place-zug")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Zug ZG\", \"version\": 4}"))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("{\"name\": \"Zug ZG\", \"version\": 5}");
    }

    @Test
    void patch_withoutVersion_isRefused() {
        ProblemAssert.assertThat(mvc.patch()
                        .uri("/api/places/place-zug")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"distinct\": true}"))
                .isProblem(HttpStatus.BAD_REQUEST, "version is required");
    }

    @Test
    void patch_nameOfAnotherPlaceThere_answersConflict() {
        given(manage.edit(anyString(), any(), anyLong())).willThrow(new DuplicatePlaceException("Cham"));

        ProblemAssert.assertThat(mvc.patch()
                        .uri("/api/places/place-zug")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Cham\", \"version\": 0}"))
                .isProblem(HttpStatus.CONFLICT, "A place like 'Cham' is already stored");
    }

    @Test
    void merge_otherPlace_mergesItIntoThisOne() {
        given(manage.merge(PlaceFixture.ZUG, "place-zug-2"))
                .willReturn(PlaceFixture.city().build());

        assertThat(mvc.post()
                        .uri("/api/places/place-zug/merge")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"placeId\": \"place-zug-2\"}"))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("{\"id\": \"place-zug\"}");
    }

    @Test
    void unmark_spelling_returnsItWaiting() {
        given(manage.unmark("zug")).willReturn(PlaceAliasFixture.create().build());

        assertThat(mvc.delete().uri("/api/place-aliases/zug"))
                .hasStatusOk()
                .bodyJson()
                .isLenientlyEqualTo("{\"key\": \"zug\", \"state\": \"pending\", \"placeIds\": []}");
    }
}
