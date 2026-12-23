package io.github.akolpako.jobscrawler.application.place;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.fake.FakePlaceRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeTownFileSource;
import io.github.akolpako.jobscrawler.application.fake.FakeTownRepository;
import io.github.akolpako.jobscrawler.application.fake.ForwardingTownRepository;
import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.application.fake.QueuedExecutor;
import io.github.akolpako.jobscrawler.application.fake.UnreachableTownFileSource;
import io.github.akolpako.jobscrawler.application.port.in.place.UnknownPlaceException;
import io.github.akolpako.jobscrawler.application.port.out.place.TownRepository;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceFixture;
import io.github.akolpako.jobscrawler.domain.fixture.TownFixture;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.place.Town;
import io.github.akolpako.jobscrawler.domain.place.TownFile;
import io.github.akolpako.jobscrawler.domain.shared.IllegalTransitionException;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class TownFileServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-24T08:00:00Z");

    private final FakePlaceRepository places = new FakePlaceRepository();
    private final FakeTownRepository towns = new FakeTownRepository();
    private final QueuedExecutor executor = new QueuedExecutor();
    private final MutableClock clock = new MutableClock(NOW);
    private final TownFileService service =
            new TownFileService(places, towns, new FakeTownFileSource(), executor, clock);

    private Place switzerland() {
        return places.insert(PlaceFixture.country().unsaved().build());
    }

    private Place germany() {
        return places.insert(PlaceFixture.country()
                .unsaved()
                .withCode("DE")
                .withName("Germany")
                .build());
    }

    private Place spain() {
        return places.insert(PlaceFixture.country()
                .unsaved()
                .withCode("ES")
                .withName("Spain")
                .build());
    }

    private TownFile.State stateOf(String country) {
        return towns.findFile(country).orElseThrow().state();
    }

    @Test
    void download_country_isLoadingUntilTheDownloadRuns() {
        Place country = switzerland();

        service.download(country.id());

        assertThat(stateOf("CH")).isEqualTo(new TownFile.State.Loading(NOW, NOW.plus(TownFile.LEASE), null));
    }

    @Test
    void download_country_storesItsTownsAndIsReady() {
        service.download(switzerland().id());

        executor.runAll();

        assertThat(stateOf("CH")).isEqualTo(new TownFile.State.Ready(NOW, 13200, false));
        assertThat(towns.countTownsStartingWith(Set.of("CH"), "magenwil")).isEqualTo(1);
    }

    @Test
    void download_spain_storesItsTownsInTheirRegions() {
        service.download(spain().id());

        executor.runAll();

        assertThat(stateOf("ES")).isEqualTo(new TownFile.State.Ready(NOW, 1482, false));
        assertThat(towns.findTownsNamed("ES", "getafe"))
                .singleElement()
                .extracting(Town::region)
                .isEqualTo("ES-MD");
    }

    @Test
    void download_fileCannotBeHad_failsWithTheReason() {
        service.download(germany().id());

        executor.runAll();

        assertThat(stateOf("DE")).isEqualTo(new TownFile.State.Failed(NOW, "download.geonames.org did not answer"));
    }

    @Test
    void download_downloadingAlready_isRefused() {
        Place country = switzerland();
        service.download(country.id());

        assertThatThrownBy(() -> service.download(country.id()))
                .isInstanceOf(IllegalTransitionException.class)
                .hasMessage("The towns of Switzerland are downloading already");
    }

    @Test
    void download_stoppedDownload_startsAgain() {
        Place country = switzerland();
        service.download(country.id());
        clock.advance(TownFile.LEASE);

        service.download(country.id());
        executor.runAll();

        assertThat(stateOf("CH")).isEqualTo(new TownFile.State.Ready(NOW.plus(TownFile.LEASE), 13200, false));
    }

    @Test
    void download_notACountry_isRefused() {
        Place region = places.insert(
                PlaceFixture.region().unsaved().withParentId(switzerland().id()).build());

        assertThatThrownBy(() -> service.download(region.id())).isInstanceOf(InvalidValueException.class);
    }

    @Test
    void download_unknownPlace_isRefused() {
        assertThatThrownBy(() -> service.download("place-gone")).isInstanceOf(UnknownPlaceException.class);
    }

    @Test
    void requestMissing_downloadsOnlyCountriesWithoutAFile() {
        switzerland();
        Place germany = germany();
        service.download(germany.id());
        executor.runAll();
        clock.advance(Duration.ofMinutes(1));

        service.requestMissing();
        executor.runAll();

        assertThat(stateOf("CH")).isEqualTo(new TownFile.State.Ready(NOW.plus(Duration.ofMinutes(1)), 13200, false));
        assertThat(stateOf("DE")).isEqualTo(new TownFile.State.Failed(NOW, "download.geonames.org did not answer"));
    }

    private void outdatedFile(String country) {
        towns.insertFile(new TownFile(country, new TownFile.State.Ready(NOW, 1, true), null));
        towns.insertTowns(List.of(TownFixture.create()
                .withId("2950159")
                .withName("Berlin")
                .withCountry(country)
                .withRegion("DE-BE")
                .build()));
    }

    @Test
    void requestMissing_outdatedFile_isDownloadedAgain() {
        switzerland();
        outdatedFile("CH");

        service.requestMissing();
        executor.runAll();

        assertThat(stateOf("CH")).isEqualTo(new TownFile.State.Ready(NOW, 13200, false));
    }

    @Test
    void requestMissing_outdatedFileCannotBeHad_keepsTheOldTowns() {
        germany();
        outdatedFile("DE");

        service.requestMissing();
        executor.runAll();

        assertThat(stateOf("DE")).isEqualTo(new TownFile.State.Ready(NOW, 1, true));
        assertThat(towns.countTownsStartingWith(Set.of("DE"), "berlin")).isEqualTo(1);
    }

    @Test
    void requestMissing_outdatedDownloadStoppedWithTheServer_startsAgain() {
        switzerland();
        outdatedFile("CH");
        service.requestMissing();
        clock.advance(TownFile.LEASE);

        service.requestMissing();
        executor.runAll();

        assertThat(stateOf("CH")).isEqualTo(new TownFile.State.Ready(NOW.plus(TownFile.LEASE), 13200, false));
    }

    private void serverStopsWhileReplacing() {
        outdatedFile("CH");
        new TownFileService(places, new StopsAfterDeleting(towns), new FakeTownFileSource(), executor, clock)
                .requestMissing();
        assertThatThrownBy(executor::runAll).isInstanceOf(ServerStopped.class);
        clock.advance(TownFile.LEASE);
    }

    @Test
    void download_afterAStopThatDeletedTheOldTowns_failsForGood() {
        Place country = switzerland();
        serverStopsWhileReplacing();

        new TownFileService(places, towns, new UnreachableTownFileSource(), executor, clock).download(country.id());
        executor.runAll();

        assertThat(stateOf("CH"))
                .isEqualTo(new TownFile.State.Failed(NOW.plus(TownFile.LEASE), "download.geonames.org did not answer"));
    }

    @Test
    void download_takenOverBeforeReplacing_leavesTheTownsAlone() {
        Place country = switzerland();
        outdatedFile("CH");
        service.requestMissing();
        clock.advance(TownFile.LEASE);
        new TownFileService(places, towns, new UnreachableTownFileSource(), executor, clock).download(country.id());

        executor.runAll();

        assertThat(stateOf("CH")).isEqualTo(new TownFile.State.Ready(NOW, 1, true));
        assertThat(towns.countTownsStartingWith(Set.of("CH"), "berlin")).isEqualTo(1);
    }

    private static final class ServerStopped extends Error {}

    private static final class StopsAfterDeleting extends ForwardingTownRepository {

        private StopsAfterDeleting(TownRepository delegate) {
            super(delegate);
        }

        @Override
        public void deleteTowns(String country) {
            super.deleteTowns(country);
            throw new ServerStopped();
        }
    }
}
