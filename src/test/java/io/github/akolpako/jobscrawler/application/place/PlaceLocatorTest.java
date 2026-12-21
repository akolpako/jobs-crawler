package io.github.akolpako.jobscrawler.application.place;

import static io.github.akolpako.jobscrawler.application.fake.StoredVacancies.store;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;

import io.github.akolpako.jobscrawler.application.fake.FakePlaceRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeVacancyRepository;
import io.github.akolpako.jobscrawler.application.fake.ForwardingPlaceRepository;
import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.application.port.out.place.DuplicateAliasException;
import io.github.akolpako.jobscrawler.domain.assertion.VacancyAssert;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceAliasFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyFixture;
import io.github.akolpako.jobscrawler.domain.place.AliasState;
import io.github.akolpako.jobscrawler.domain.place.PlaceAlias;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PlaceLocatorTest {

    private static final Instant NOW = Instant.parse("2026-11-23T08:00:00Z");

    private final FakePlaceRepository places = new FakePlaceRepository();
    private final FakeVacancyRepository vacancies = new FakeVacancyRepository();
    private final PlaceLocator locator = new PlaceLocator(places, vacancies, new MutableClock(NOW));

    @Test
    void locate_newSpelling_isStoredWaitingForTheAgent() {
        locator.locate(List.of("8005 Zürich"));

        assertThat(places.getAlias("zurich"))
                .extracting(PlaceAlias::raw, PlaceAlias::state, PlaceAlias::by, PlaceAlias::at)
                .containsExactly("8005 Zürich", new AliasState.Pending(), Actor.SYSTEM, NOW);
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
        PlaceLocator raced = new PlaceLocator(new AnotherInstanceStoresFirst(places), vacancies, new MutableClock(NOW));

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
