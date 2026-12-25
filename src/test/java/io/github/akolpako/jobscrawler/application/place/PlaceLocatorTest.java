package io.github.akolpako.jobscrawler.application.place;

import static io.github.akolpako.jobscrawler.application.fake.StoredVacancies.store;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;

import io.github.akolpako.jobscrawler.application.fake.FakePlaceRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeSourceConfigRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeTownFileSource;
import io.github.akolpako.jobscrawler.application.fake.FakeTownRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeVacancyRepository;
import io.github.akolpako.jobscrawler.application.fake.ForwardingPlaceRepository;
import io.github.akolpako.jobscrawler.application.fake.ForwardingVacancyRepository;
import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.application.fake.QueuedExecutor;
import io.github.akolpako.jobscrawler.application.port.out.place.DuplicateAliasException;
import io.github.akolpako.jobscrawler.application.port.out.place.PlaceRepository;
import io.github.akolpako.jobscrawler.application.port.out.vacancy.VacancyRepository;
import io.github.akolpako.jobscrawler.domain.assertion.VacancyAssert;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceAliasFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceFixture;
import io.github.akolpako.jobscrawler.domain.fixture.SourceConfigFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.place.AliasState;
import io.github.akolpako.jobscrawler.domain.place.PlaceAlias;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PlaceLocatorTest {

    private static final Instant NOW = Instant.parse("2026-11-23T08:00:00Z");

    private final FakePlaceRepository places = new FakePlaceRepository();
    private final FakeVacancyRepository vacancies = new FakeVacancyRepository();
    private final PlaceLocator locator = locator(places, vacancies);

    private static PlaceLocator locator(PlaceRepository places, VacancyRepository vacancies) {
        MutableClock clock = new MutableClock(NOW);
        FakeSourceConfigRepository sources = new FakeSourceConfigRepository();
        sources.replace(SourceConfigFixture.create().withId("jobsch").build());
        SpellingRecognition recognition = new SpellingRecognition(
                new PlaceStores(places, vacancies, sources),
                neverEndingDownloads(places, clock),
                new SourceCountries(Map.of("jobsch", Set.of("CH"))),
                clock);
        return new PlaceLocator(places, vacancies, recognition, clock);
    }

    private static TownFileService neverEndingDownloads(PlaceRepository places, MutableClock clock) {
        return new TownFileService(
                new UserCountries(places, new FakeSourceConfigRepository(), new SourceCountries(Map.of())),
                new FakeTownRepository(),
                new FakeTownFileSource(),
                new QueuedExecutor(),
                clock);
    }

    @Test
    void locate_newSpellingOfOneCity_givesItsPlace() {
        Map<String, List<String>> located = locator.locate(List.of("Zürich", "Cham"));

        assertThat(located)
                .containsExactly(
                        Map.entry("zurich", places.getAlias("zurich").state().placeIds()));
    }

    @Test
    void catchUp_spellingMarkedMeanwhile_givesItsVacanciesThePlaces() {
        Vacancy vacancy = store(vacancies, VacancyFixture.create().withCity("Zug"));
        places.insertAlias(PlaceAliasFixture.create()
                .unsaved()
                .withRaw("Zug")
                .resolved("p1")
                .build());

        locator.catchUp(List.of("6300 Zug"), Map.of());

        VacancyAssert.assertThat(vacancies.get(vacancy)).hasPlaces("p1");
    }

    @Test
    void catchUp_spellingDecidedMeanwhileToGetNoPlace_takesThePlacesOff() {
        Vacancy vacancy =
                store(vacancies, VacancyFixture.create().withCity("Opportunity").withPlaceIds("p1"));
        places.insertAlias(PlaceAliasFixture.create()
                .unsaved()
                .withRaw("Opportunity")
                .noPlace()
                .build());

        locator.catchUp(List.of("Opportunity"), Map.of("opportunity", List.of("p1")));

        VacancyAssert.assertThat(vacancies.get(vacancy)).hasPlaces();
    }

    @Test
    void locate_newSpellingNotRecognized_isStoredWaitingForTheAgent() {
        locator.locate(List.of("8005 Musterdorf"));

        assertThat(places.getAlias("musterdorf"))
                .extracting(PlaceAlias::raw, PlaceAlias::state, PlaceAlias::by, PlaceAlias::at)
                .containsExactly("8005 Musterdorf", new AliasState.Pending(), Actor.SYSTEM, NOW);
    }

    @Test
    void locate_resolvedSpelling_givesItsPlaces() {
        places.insertAlias(PlaceAliasFixture.create()
                .unsaved()
                .withRaw("Zug")
                .resolved("p1")
                .build());

        assertThat(locator.locate(List.of("ZUG", "Cham"))).containsOnly(entry("zug", List.of("p1")));
    }

    @Test
    void locate_spellingStoredByAnotherInstanceMeanwhile_isLeftToIt() {
        PlaceLocator raced = locator(new AnotherInstanceStoresFirst(places), vacancies);

        raced.locate(List.of("Zug"));

        assertThat(places.getAlias("zug").by()).isEqualTo(Actor.AGENT);
    }

    @Test
    void locate_cityWithoutLetters_storesNothing() {
        locator.locate(List.of("8000"));

        assertThat(places.findAliasesByKeys(List.of(""))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "Undefined", "8000 NULL"})
    void locate_wordForNoValue_storesNoSpelling(String city) {
        locator.locate(List.of(city));

        assertThat(places.findAliasesByKeys(List.of("null", "undefined"))).isEmpty();
    }

    @Test
    void recordSpellings_citiesOfStoredVacancies_storesEachSpellingOnce() {
        store(vacancies, VacancyFixture.create().withIdAndSource("v1").withCity("Zürich"));
        store(vacancies, VacancyFixture.create().withIdAndSource("v2").withCity("Zurich"));
        store(vacancies, VacancyFixture.create().withIdAndSource("v3").withCity("Bern"));

        int recorded = locator.recordSpellings();

        assertThat(recorded).isEqualTo(2);
    }

    @Test
    void recordSpellings_secondTime_storesNothing() {
        store(vacancies, VacancyFixture.create().withCity("Zürich"));
        locator.recordSpellings();

        assertThat(locator.recordSpellings()).isZero();
    }

    @Test
    void recordSpellings_resolvedSpelling_givesItsVacanciesThePlaces() {
        places.insertAlias(PlaceAliasFixture.create()
                .unsaved()
                .withRaw("Zug")
                .resolved("p1")
                .build());
        Vacancy vacancy = store(vacancies, VacancyFixture.create().withCity("Zug"));

        locator.recordSpellings();

        VacancyAssert.assertThat(vacancies.get(vacancy)).hasPlaces("p1");
    }

    @Nested
    class ReturnWrongCountries {

        private String switzerlandId;
        private String bernId;

        @BeforeEach
        void storePlaces() {
            switzerlandId = Objects.requireNonNull(
                    places.insert(PlaceFixture.country().unsaved().build()).id());
            bernId = Objects.requireNonNull(places.insert(PlaceFixture.city()
                            .unsaved()
                            .withParentId(switzerlandId)
                            .build())
                    .id());
        }

        private void marked(PlaceAliasFixture fixture) {
            places.insertAlias(fixture.unsaved().build());
        }

        private Vacancy vacancyIn(String id, String city, String... placeIds) {
            return store(
                    vacancies,
                    VacancyFixture.create().withIdAndSource(id).withCity(city).withPlaceIds(placeIds));
        }

        @Test
        void returnWrongCountries_agentsCountryOnACity_waitsAgainAndItsVacancyLosesThePlace() {
            marked(PlaceAliasFixture.create().withRaw("Balzers").resolved(switzerlandId));
            Vacancy vacancy = vacancyIn("v1", "Balzers", switzerlandId);

            int returned = locator.returnWrongCountries();

            assertThat(returned).isEqualTo(1);
            assertThat(places.getAlias("balzers"))
                    .extracting(PlaceAlias::state, PlaceAlias::by)
                    .containsExactly(new AliasState.Pending(), Actor.SYSTEM);
            VacancyAssert.assertThat(vacancies.get(vacancy)).hasPlaces();
        }

        @Test
        void returnWrongCountries_countryNamed_stays() {
            marked(PlaceAliasFixture.create().withRaw("Schweiz").resolved(switzerlandId));
            Vacancy vacancy = vacancyIn("v1", "Schweiz", switzerlandId);

            int returned = locator.returnWrongCountries();

            assertThat(returned).isZero();
            VacancyAssert.assertThat(vacancies.get(vacancy)).hasPlaces(switzerlandId);
        }

        @Test
        void returnWrongCountries_cityOnItsSpelling_stays() {
            marked(PlaceAliasFixture.create().withRaw("Bern").resolved(bernId));

            int returned = locator.returnWrongCountries();

            assertThat(returned).isZero();
        }

        @Test
        void returnWrongCountries_usersCountryOnACity_stays() {
            marked(PlaceAliasFixture.create().withRaw("Balzers").resolvedByUser(switzerlandId));
            Vacancy vacancy = vacancyIn("v1", "Balzers", switzerlandId);

            int returned = locator.returnWrongCountries();

            assertThat(returned).isZero();
            assertThat(places.getAlias("balzers").by()).isEqualTo(Actor.USER);
            VacancyAssert.assertThat(vacancies.get(vacancy)).hasPlaces(switzerlandId);
        }

        @Test
        void returnWrongCountries_secondTime_changesNothing() {
            marked(PlaceAliasFixture.create().withRaw("Balzers").resolved(switzerlandId));
            locator.returnWrongCountries();
            PlaceAlias afterFirst = places.getAlias("balzers");

            int returned = locator.returnWrongCountries();

            assertThat(returned).isZero();
            assertThat(places.getAlias("balzers")).isEqualTo(afterFirst);
        }

        @Test
        void returnWrongCountries_severalSpellings_clearsTheVacanciesInOneWrite() {
            marked(PlaceAliasFixture.create().withRaw("Balzers").resolved(switzerlandId));
            marked(PlaceAliasFixture.create().withRaw("Vaduz").resolved(switzerlandId));
            CountingClears counted = new CountingClears(vacancies);

            locator(places, counted).returnWrongCountries();

            assertThat(counted.cleared)
                    .singleElement()
                    .satisfies(keys -> assertThat(keys).containsExactlyInAnyOrder("balzers", "vaduz"));
        }
    }

    private static final class CountingClears extends ForwardingVacancyRepository {

        private final List<Collection<String>> cleared = new ArrayList<>();

        CountingClears(FakeVacancyRepository vacancies) {
            super(vacancies);
        }

        @Override
        public void clearPlaces(Collection<String> placeKeys) {
            cleared.add(placeKeys);
            super.clearPlaces(placeKeys);
        }
    }

    private static final class AnotherInstanceStoresFirst extends ForwardingPlaceRepository {

        private final FakePlaceRepository places;

        AnotherInstanceStoresFirst(FakePlaceRepository places) {
            super(places);
            this.places = places;
        }

        @Override
        public PlaceAlias insertAlias(PlaceAlias alias) {
            places.insertAlias(PlaceAliasFixture.create()
                    .unsaved()
                    .withRaw(alias.raw())
                    .resolved("p1")
                    .build());
            throw new DuplicateAliasException(alias.key());
        }
    }
}
