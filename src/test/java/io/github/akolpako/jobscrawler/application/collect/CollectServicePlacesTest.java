package io.github.akolpako.jobscrawler.application.collect;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.application.fake.FakePlaceRepository;
import io.github.akolpako.jobscrawler.application.fake.ForwardingPlaceRepository;
import io.github.akolpako.jobscrawler.application.port.in.collect.CollectCommand;
import io.github.akolpako.jobscrawler.domain.assertion.RunsAssert;
import io.github.akolpako.jobscrawler.domain.assertion.VacancyAssert;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceAliasFixture;
import io.github.akolpako.jobscrawler.domain.fixture.VacancyCardFixture;
import io.github.akolpako.jobscrawler.domain.place.AliasState;
import io.github.akolpako.jobscrawler.domain.place.PlaceAlias;
import io.github.akolpako.jobscrawler.domain.run.RunStatus;
import io.github.akolpako.jobscrawler.domain.vacancy.Vacancy;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.util.Collection;
import java.util.List;
import org.junit.jupiter.api.Test;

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
