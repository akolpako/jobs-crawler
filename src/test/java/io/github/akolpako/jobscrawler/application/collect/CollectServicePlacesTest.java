package io.github.akolpako.jobscrawler.application.collect;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.application.fake.FakePlaceRepository;
import io.github.akolpako.jobscrawler.application.fake.ForwardingPlaceRepository;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectCommand;
import io.github.akolpako.jobscrawler.domain.assertion.RunsAssert;
import io.github.akolpako.jobscrawler.domain.assertion.VacancyAssert;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceAliasFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyCardFixture;
import io.github.akolpako.jobscrawler.domain.place.AliasState;
import io.github.akolpako.jobscrawler.domain.place.PlaceAlias;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.util.Collection;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

class CollectServicePlacesTest extends CollectHarness {

    private void cardIn(String city) {
        jobsch.withPages(
                        "java",
                        List.of(VacancyCardFixture.create()
                                .withExternalId("a1")
                                .withCity(city)
                                .build()))
                .withText("a1", "Java and Spring.");
    }

    private void waiting(String spelling) {
        places.insertAlias(
                PlaceAliasFixture.create().unsaved().withRaw(spelling).build());
    }

    private Vacancy collected() {
        return vacancies.findByStatus(VacancyStatus.FETCHED).getFirst();
    }

    @Test
    void start_cardOfResolvedSpelling_getsItsPlaces() {
        places.insertAlias(PlaceAliasFixture.create()
                .unsaved()
                .withRaw("Zug")
                .resolved("p1")
                .build());
        cardIn("6300 Zug");

        service().start(CollectCommand.ALL);

        VacancyAssert.assertThat(collected()).hasPlaces("p1");
    }

    @ParameterizedTest
    @CsvSource({"RU, Москва, Moscow", "RU, Санкт-Петербург, Saint Petersburg", "CH, Zürich, Zürich"})
    void start_cardOfNewSpellingOfOneCity_getsItsPlace(String country, String city, String place) {
        jobsch.withCountries(country);
        cardIn(city);

        service().start(CollectCommand.ALL);

        assertThat(collected().placeIds())
                .singleElement()
                .extracting(id -> places.get(id).name())
                .isEqualTo(place);
    }

    @Test
    void start_cardOfNameSeveralCitiesHave_waitsForTheAgent() {
        jobsch.withCountries("RU");
        cardIn("Киров");

        service().start(CollectCommand.ALL);

        assertThat(places.getAlias("киров").state()).isEqualTo(new AliasState.Pending());
        VacancyAssert.assertThat(collected()).hasPlaces();
    }

    @Test
    void start_cardOfSpellingTheUserMarked_keepsTheUsersPlace() {
        jobsch.withCountries("CH");
        places.insertAlias(PlaceAliasFixture.create()
                .unsaved()
                .withRaw("Zürich")
                .resolvedByUser("p1")
                .build());
        cardIn("Zürich");

        service().start(CollectCommand.ALL);

        VacancyAssert.assertThat(collected()).hasPlaces("p1");
    }

    @Test
    void start_cardOfSpellingThatGetsNoPlace_getsNoneAndAsksNobody() {
        jobsch.withCountries("CH");
        PlaceAlias decided = places.insertAlias(
                PlaceAliasFixture.create().unsaved().withRaw("Zürich").noPlace().build());
        cardIn("8001 Zürich");

        service().start(CollectCommand.ALL);

        VacancyAssert.assertThat(collected()).hasPlaces();
        assertThat(collected().city()).isEqualTo("8001 Zürich");
        assertThat(places.getAlias("zurich")).isEqualTo(decided);
    }

    @Test
    void start_spellingMarkedWhileThePageIsStored_givesTheCardItsPlaces() {
        placesInUse = new MarkedAfterTheLook(places);
        cardIn("Cham");

        service().start(CollectCommand.ALL);

        VacancyAssert.assertThat(collected()).hasPlaces("p1");
    }

    @ParameterizedTest
    @MethodSource("statesWithoutPlaces")
    void start_placeTakenFromTheSpellingWhileThePageIsStored_leavesTheCardWithoutPlaces(AliasState state) {
        places.insertAlias(PlaceAliasFixture.create()
                .unsaved()
                .withRaw("Opportunity")
                .resolved("p1")
                .build());
        placesInUse = new ChangedAfterTheLook(places, state);
        cardIn("Opportunity");

        service().start(CollectCommand.ALL);

        VacancyAssert.assertThat(collected()).hasPlaces();
        assertThat(places.getAlias("opportunity").state()).isEqualTo(state);
    }

    private static List<AliasState> statesWithoutPlaces() {
        return List.of(new AliasState.NoPlace(), new AliasState.Remote(), new AliasState.Pending());
    }

    @Test
    void start_cardOfNewSpelling_storesTheSpellingWaitingForTheAgent() {
        cardIn("Cham");

        service().start(CollectCommand.ALL);

        assertThat(places.getAlias("cham").state()).isEqualTo(new AliasState.Pending());
        VacancyAssert.assertThat(collected()).hasPlaces();
    }

    @Test
    void start_dryRun_storesNoSpelling() {
        cardIn("Cham");

        service().start(DRY_RUN);

        assertThat(places.findAlias("cham")).isEmpty();
    }

    @Test
    void start_spellingWaitingFromBefore_isRecognized() {
        jobsch.withCountries("CH");
        waiting("Zürich");
        cardIn("Cham");

        service().start(CollectCommand.ALL);

        assertThat(places.getAlias("zurich").by()).isEqualTo(Actor.SYSTEM);
        assertThat(places.getAlias("zurich").state()).isInstanceOf(AliasState.Resolved.class);
    }

    @Test
    void start_dryRunWithSpellingWaitingFromBefore_leavesItWaiting() {
        jobsch.withCountries("CH");
        waiting("Zürich");
        cardIn("Cham");

        service().start(DRY_RUN);

        assertThat(places.getAlias("zurich").state()).isEqualTo(new AliasState.Pending());
    }

    @Test
    void start_userCountryStoredWithoutAFileOfTowns_downloadsIt() {
        jobsch.withCountries("CH");
        places.insert(PlaceFixture.country().unsaved().build());
        cardIn("Zug");

        service().start(CollectCommand.ALL);

        assertThat(towns.findFile("CH")).isPresent();
    }

    @Test
    void start_countryAbroadStoredWithoutAFileOfTowns_downloadsNothing() {
        jobsch.withCountries("CH");
        places.insert(PlaceFixture.country()
                .unsaved()
                .withCode("ES")
                .withName("Spain")
                .build());
        cardIn("Zug");

        service().start(CollectCommand.ALL);

        assertThat(towns.findFile("ES")).isEmpty();
    }

    @Test
    void start_lookupFails_storesTheCardWithoutPlaces() {
        placesInUse = new StoreDown(places);
        cardIn("Zug");

        service().start(CollectCommand.ALL);

        VacancyAssert.assertThat(collected()).hasPlaces();
    }

    @Test
    void start_lookupFails_recordsTheErrorAndEndsOk() {
        placesInUse = new StoreDown(places);
        cardIn("Zug");

        List<String> runIds = service().start(CollectCommand.ALL);

        RunsAssert.assertThat(runsOf(runIds))
                .singleElement()
                .hasStatus(RunStatus.OK)
                .hasErrors("Places of the cards not looked up: java.lang.IllegalStateException: places are down");
    }

    private static final class MarkedAfterTheLook extends ForwardingPlaceRepository {

        private final FakePlaceRepository places;

        MarkedAfterTheLook(FakePlaceRepository places) {
            super(places);
            this.places = places;
        }

        @Override
        public PlaceAlias insertAlias(PlaceAlias alias) {
            PlaceAlias stored = places.insertAlias(alias);
            places.updateAlias(stored.marked(new AliasState.Resolved(List.of("p1")), Actor.AGENT, alias.at()));
            return stored;
        }
    }

    private static final class ChangedAfterTheLook extends ForwardingPlaceRepository {

        private final FakePlaceRepository places;
        private final AliasState state;

        ChangedAfterTheLook(FakePlaceRepository places, AliasState state) {
            super(places);
            this.places = places;
            this.state = state;
        }

        @Override
        public List<PlaceAlias> findAliasesByKeys(Collection<String> keys) {
            List<PlaceAlias> looked = places.findAliasesByKeys(keys);
            looked.stream()
                    .filter(alias -> alias.state() instanceof AliasState.Resolved)
                    .forEach(alias -> places.updateAlias(alias.marked(state, Actor.USER, alias.at())));
            return looked;
        }
    }

    private static final class StoreDown extends ForwardingPlaceRepository {

        StoreDown(FakePlaceRepository places) {
            super(places);
        }

        @Override
        public List<PlaceAlias> findAliasesByKeys(Collection<String> keys) {
            throw new IllegalStateException("places are down");
        }
    }
}
