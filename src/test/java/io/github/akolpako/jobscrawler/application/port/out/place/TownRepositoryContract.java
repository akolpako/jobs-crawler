package io.github.akolpako.jobscrawler.application.port.out.place;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.fixture.TownFixture;
import io.github.akolpako.jobscrawler.domain.place.Town;
import io.github.akolpako.jobscrawler.domain.place.TownFile;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

public abstract class TownRepositoryContract {

    private static final Instant NOW = Instant.parse("2026-11-24T08:00:00Z");

    protected abstract TownRepository repository();

    private void storeTowns(Town... towns) {
        repository().insertTowns(List.of(towns));
    }

    @Test
    void insertFile_isFoundWithFirstVersion() {
        TownFile stored = repository().insertFile(TownFile.loading("CH", NOW));

        assertThat(repository().findFile("CH")).contains(stored);
        assertThat(stored.version()).isZero();
    }

    @Test
    void insertFile_startedWithinAMillisecond_isFoundAsStarted() {
        TownFile stored = repository().insertFile(TownFile.loading("CH", NOW.plusNanos(123_456)));

        assertThat(repository().findFile("CH"))
                .get()
                .extracting(TownFile::state)
                .isEqualTo(stored.state());
    }

    @Test
    void insertFile_countryStoredAlready_isRefused() {
        repository().insertFile(TownFile.loading("CH", NOW));

        assertThatThrownBy(() -> repository().insertFile(TownFile.loading("CH", NOW)))
                .isInstanceOf(ConcurrentUpdateException.class);
    }

    @Test
    void updateFile_eachState_isFoundUnchanged() {
        TownFile loading = repository().insertFile(TownFile.loading("CH", NOW));
        TownFile ready = repository().updateFile(loading.ready(NOW, 13200));

        TownFile failed = repository().updateFile(ready.failed(NOW, "download.geonames.org answered 503"));

        assertThat(repository().findFiles()).containsExactly(failed);
        assertThat(failed.version()).isEqualTo(2L);
    }

    @Test
    void updateFile_outdatedAndItsReload_areFoundUnchanged() {
        TownFile outdated =
                repository().insertFile(new TownFile("RU", new TownFile.State.Ready(NOW, 2500, true), null));

        assertThat(repository().findFile("RU")).contains(outdated);

        TownFile reloading = repository().updateFile(outdated.reloading(NOW));

        assertThat(repository().findFile("RU")).contains(reloading);
    }

    @Test
    void updateFile_staleVersion_isRefused() {
        TownFile loading = repository().insertFile(TownFile.loading("CH", NOW));
        repository().updateFile(loading.ready(NOW, 13200));

        assertThatThrownBy(() -> repository().updateFile(loading.failed(NOW, "stopped")))
                .isInstanceOf(ConcurrentUpdateException.class);
    }

    @Test
    void deleteFile_removesTheFileAndTheTownsOfItsCountryOnly() {
        repository().insertFile(TownFile.loading("CH", NOW));
        storeTowns(
                TownFixture.create().build(),
                TownFixture.create()
                        .withId("2950159")
                        .withName("Berlin")
                        .withCountry("DE")
                        .withRegion("DE-BE")
                        .build());

        repository().deleteFile("CH");

        assertThat(repository().findFile("CH")).isEmpty();
        assertThat(repository().findTownsNamed("CH", "magenwil")).isEmpty();
        assertThat(repository().findTownsNamed("DE", "berlin"))
                .extracting(Town::name)
                .containsExactly("Berlin");
    }

    @Test
    void findTownsNamed_anyOfItsNames_findsTheTownWithEveryField() {
        Town geneva = TownFixture.create()
                .withId("2660646")
                .withName("Geneva")
                .withRegion("CH-GE")
                .withPopulation(183981)
                .withOtherNames("Genf", "Genève")
                .build();
        storeTowns(geneva);

        List<Town> found = repository().findTownsNamed("CH", "geneve");

        assertThat(found).containsExactly(geneva);
    }

    @Test
    void findTownsNamed_townWithoutRegion_keepsNoRegion() {
        Town town = TownFixture.create().withRegion(null).build();
        storeTowns(town);

        assertThat(repository().findTownsNamed("CH", "magenwil")).containsExactly(town);
    }

    @Test
    void findTownsStartingWith_largerFirstWithinTheLimitAndCountries() {
        storeTowns(
                TownFixture.create()
                        .withId("1")
                        .withName("Magden")
                        .withPopulation(3400)
                        .build(),
                TownFixture.create()
                        .withId("2")
                        .withName("Mägenwil")
                        .withPopulation(2100)
                        .build(),
                TownFixture.create()
                        .withId("3")
                        .withName("Magdeburg")
                        .withCountry("DE")
                        .withRegion("DE-ST")
                        .withPopulation(244329)
                        .build(),
                TownFixture.create()
                        .withId("4")
                        .withName("Maggia")
                        .withPopulation(800)
                        .build());

        List<Town> found = repository().findTownsStartingWith(Set.of("CH"), "mag", 2);

        assertThat(found).extracting(Town::name).containsExactly("Magden", "Mägenwil");
    }

    @Test
    void countTownsStartingWith_countsEveryMatchOfTheCountries() {
        storeTowns(
                TownFixture.create().withId("1").withName("Magden").build(),
                TownFixture.create().withId("2").withName("Mägenwil").build(),
                TownFixture.create().withId("3").withName("Baden").build());

        long count = repository().countTownsStartingWith(Set.of("CH"), "mag");

        assertThat(count).isEqualTo(2);
    }
}
