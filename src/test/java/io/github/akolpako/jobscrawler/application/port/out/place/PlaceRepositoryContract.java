package io.github.akolpako.jobscrawler.application.port.out.place;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceAliasFixture;
import io.github.akolpako.jobscrawler.domain.fixture.PlaceFixture;
import io.github.akolpako.jobscrawler.domain.place.AliasState.AliasKind;
import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.place.PlaceAlias;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

public abstract class PlaceRepositoryContract {

    protected abstract PlaceRepository repository();

    private Place cityNamed(String name) {
        return repository().insert(PlaceFixture.city().unsaved().withName(name).build());
    }

    private static Place cityInSwitzerland(String name) {
        return PlaceFixture.city()
                .unsaved()
                .withName(name)
                .withParentId(PlaceFixture.SWITZERLAND)
                .build();
    }

    @Test
    void insert_everyField_isFoundUnchanged() {
        Place place = PlaceFixture.city()
                .unsaved()
                .withPossibleDuplicateOf("place-cham")
                .withBy(Actor.USER)
                .build();

        Place stored = repository().insert(place);

        assertThat(repository().findById(stored.id()))
                .get()
                .usingRecursiveComparison()
                .ignoringFields("id", "version")
                .isEqualTo(place);
    }

    @Test
    void insert_twoPlaces_getDifferentIdsAndFirstVersion() {
        Place first = cityNamed("Zug");

        Place second = cityNamed("Cham");

        assertThat(second.id()).isNotEqualTo(first.id());
        assertThat(second.version()).isZero();
    }

    @Test
    void insert_placeWithId_isRejected() {
        assertThatThrownBy(() -> repository().insert(PlaceFixture.city().build()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void insert_sameCode_throwsDuplicate() {
        repository().insert(PlaceFixture.region().unsaved().build());

        assertThatThrownBy(() -> repository()
                        .insert(PlaceFixture.region()
                                .unsaved()
                                .withName("Kanton Zug")
                                .build()))
                .isInstanceOf(DuplicatePlaceException.class);
    }

    @Test
    void insert_sameNameKeyUnderSameParent_throwsDuplicate() {
        cityNamed("Zürich");

        assertThatThrownBy(() -> cityNamed("ZURICH")).isInstanceOf(DuplicatePlaceException.class);
    }

    @Test
    void insert_sameNameUnderAnotherParent_isStored() {
        cityNamed("Cham");

        Place other = repository()
                .insert(PlaceFixture.city()
                        .unsaved()
                        .withName("Cham")
                        .withParentId(PlaceFixture.SWITZERLAND)
                        .build());

        assertThat(repository().findById(other.id())).contains(other);
    }

    @Test
    void insert_regionAndCityOfOneNameUnderOneParent_areBothStored() {
        Place region = repository().insert(PlaceFixture.region().unsaved().build());

        Place city = repository().insert(cityInSwitzerland("Zug"));

        assertThat(repository().findAll()).containsExactly(region, city);
    }

    @Test
    void insert_sameNameKeyOfARegionUnderSameParent_throwsDuplicate() {
        repository().insert(PlaceFixture.region().unsaved().build());

        assertThatThrownBy(() -> repository()
                        .insert(PlaceFixture.region()
                                .unsaved()
                                .withCode("CH-ZH")
                                .build()))
                .isInstanceOf(DuplicatePlaceException.class);
    }

    @Test
    void update_storedVersion_raisesVersion() {
        Place stored = cityNamed("Zug");

        Place updated = repository().update(stored.distinct());

        assertThat(updated.version()).isEqualTo(1L);
    }

    @Test
    void update_staleVersion_throwsConcurrentUpdate() {
        Place stored = cityNamed("Zug");
        repository().update(stored);

        assertThatThrownBy(() -> repository().update(stored)).isInstanceOf(ConcurrentUpdateException.class);
    }

    @Test
    void update_nameOfAnotherPlaceThere_throwsDuplicate() {
        cityNamed("Zug");
        Place cham = cityNamed("Cham");
        Place renamed = cham.edited("Zug", PlaceFixture.region().build());

        assertThatThrownBy(() -> repository().update(renamed)).isInstanceOf(DuplicatePlaceException.class);
    }

    @Test
    void update_nameOfAPlaceOfAnotherKindThere_isStored() {
        repository().insert(PlaceFixture.region().unsaved().build());
        Place cham = repository().insert(cityInSwitzerland("Cham"));

        Place renamed =
                repository().update(cham.edited("Zug", PlaceFixture.country().build()));

        assertThat(repository().findById(cham.id())).contains(renamed);
    }

    @Test
    void delete_readVersion_removesIt() {
        Place stored = cityNamed("Zug");

        repository().delete(stored);

        assertThat(repository().findById(stored.id())).isEmpty();
    }

    @Test
    void delete_staleVersion_throwsConcurrentUpdate() {
        Place stored = cityNamed("Zug");
        repository().update(stored);

        assertThatThrownBy(() -> repository().delete(stored)).isInstanceOf(ConcurrentUpdateException.class);
    }

    @Test
    void delete_gone_doesNothing() {
        Place stored = cityNamed("Zug");
        repository().delete(stored);

        repository().delete(stored);

        assertThat(repository().findAll()).isEmpty();
    }

    @Test
    void findSame_codeTaken_findsThePlaceWithIt() {
        Place region = repository().insert(PlaceFixture.region().unsaved().build());

        assertThat(repository()
                        .findSame(PlaceFixture.region()
                                .unsaved()
                                .withName("Kanton Zug")
                                .build()))
                .contains(region);
    }

    @Test
    void findSame_nameTakenUnderParent_findsThePlaceWithIt() {
        Place zug = cityNamed("Zug");

        assertThat(repository()
                        .findSame(PlaceFixture.city().unsaved().withName("ZUG").build()))
                .contains(zug);
    }

    @Test
    void findSame_nameTakenUnderParentByAnotherKind_findsNothing() {
        repository().insert(PlaceFixture.region().unsaved().build());

        assertThat(repository().findSame(cityInSwitzerland("Zug"))).isEmpty();
    }

    @Test
    void findAll_byKindThenName() {
        cityNamed("Zug");
        cityNamed("Baar");
        repository().insert(PlaceFixture.region().unsaved().build());
        repository().insert(PlaceFixture.country().unsaved().build());

        assertThat(repository().findAll()).extracting(Place::name).containsExactly("Switzerland", "Zug", "Baar", "Zug");
    }

    @Test
    void insertAlias_resolved_isFoundUnchanged() {
        PlaceAlias alias = PlaceAliasFixture.create()
                .unsaved()
                .withRaw("Kanton Zug")
                .resolved("p1", "p2")
                .build();

        repository().insertAlias(alias);

        assertThat(repository().findAlias("kanton zug")).contains(alias.stored(0L));
    }

    @Test
    void insertAlias_noPlace_isFoundUnchangedAndNotLeftToTheUser() {
        PlaceAlias alias = PlaceAliasFixture.create()
                .unsaved()
                .withRaw("Opportunity")
                .noPlace()
                .build();

        repository().insertAlias(alias);

        assertThat(repository().findAlias("opportunity")).contains(alias.stored(0L));
        assertThat(repository().findAliasesByKind(Set.of(AliasKind.NO_PLACE)))
                .extracting(PlaceAlias::key)
                .containsExactly("opportunity");
        assertThat(repository().findAliasesLeftToUser()).isEmpty();
    }

    @Test
    void updateAlias_leased_isFoundWithTheLease() {
        repository().insertAlias(PlaceAliasFixture.create().unsaved().build());

        PlaceAlias leased = repository()
                .updateAlias(PlaceAliasFixture.create()
                        .leased("b1", Instant.parse("2026-11-23T08:30:00Z"))
                        .build());

        assertThat(repository().findAlias("zug")).contains(leased);
    }

    @Test
    void insertAlias_sameKey_throwsDuplicate() {
        repository()
                .insertAlias(
                        PlaceAliasFixture.create().unsaved().withRaw("Zürich").build());

        assertThatThrownBy(() -> repository()
                        .insertAlias(PlaceAliasFixture.create()
                                .unsaved()
                                .withRaw("8005 Zurich")
                                .build()))
                .isInstanceOf(DuplicateAliasException.class);
    }

    @Test
    void updateAlias_storedVersion_raisesVersion() {
        PlaceAlias stored =
                repository().insertAlias(PlaceAliasFixture.create().unsaved().build());

        PlaceAlias updated =
                repository().updateAlias(PlaceAliasFixture.create().unsure().build());

        assertThat(repository().findAlias(stored.key())).contains(updated);
        assertThat(updated.version()).isEqualTo(1L);
    }

    @Test
    void updateAlias_staleVersion_throwsConcurrentUpdate() {
        PlaceAlias stored =
                repository().insertAlias(PlaceAliasFixture.create().unsaved().build());
        repository().updateAlias(stored);

        assertThatThrownBy(() -> repository().updateAlias(stored)).isInstanceOf(ConcurrentUpdateException.class);
    }

    @Test
    void findAliasesByKeys_unknownKey_isLeftOut() {
        repository().insertAlias(PlaceAliasFixture.create().unsaved().build());

        assertThat(repository().findAliasesByKeys(List.of("zug", "cham")))
                .extracting(PlaceAlias::key)
                .containsExactly("zug");
    }

    @Test
    void findAliasesByKind_givenKinds_byKey() {
        repository()
                .insertAlias(PlaceAliasFixture.create()
                        .unsaved()
                        .withRaw("Zug")
                        .unsure()
                        .build());
        repository()
                .insertAlias(PlaceAliasFixture.create()
                        .unsaved()
                        .withRaw("Buchs")
                        .ambiguous()
                        .build());
        repository()
                .insertAlias(
                        PlaceAliasFixture.create().unsaved().withRaw("Cham").build());

        assertThat(repository().findAliasesByKind(Set.of(AliasKind.UNSURE, AliasKind.AMBIGUOUS)))
                .extracting(PlaceAlias::key)
                .containsExactly("buchs", "zug");
    }

    @Test
    void findAliasesOfPlace_resolvedAloneOrWithOthers() {
        repository()
                .insertAlias(PlaceAliasFixture.create()
                        .unsaved()
                        .withRaw("Zug")
                        .resolved("p1")
                        .build());
        repository()
                .insertAlias(PlaceAliasFixture.create()
                        .unsaved()
                        .withRaw("Zug, Baar")
                        .resolved("p2", "p1")
                        .build());
        repository()
                .insertAlias(PlaceAliasFixture.create()
                        .unsaved()
                        .withRaw("Baar")
                        .resolved("p2")
                        .build());

        assertThat(repository().findAliasesOfPlace("p1"))
                .extracting(PlaceAlias::key)
                .containsExactly("zug", "zug baar");
    }
}
