package io.github.akolpako.jobscrawler.domain.place;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.domain.fixture.PlaceFixture;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PlaceTest {

    private static final Instant NOW = Instant.parse("2026-11-23T08:00:00Z");
    private static final Place SWITZERLAND = PlaceFixture.country().build();
    private static final Place ZUG_REGION = PlaceFixture.region().build();
    private static final Place ZUG = PlaceFixture.city().build();

    @Test
    void country_code_isNamedInEnglish() {
        Place country = Place.country("de", Actor.AGENT, NOW);

        assertThat(country).extracting(Place::name, Place::code).containsExactly("Germany", "DE");
    }

    @Test
    void country_notIsoCode_isRefused() {
        assertThatThrownBy(() -> Place.country("XX", Actor.AGENT, NOW)).isInstanceOf(InvalidValueException.class);
    }

    @Test
    void under_regionOfItsCountry_takesTheCodeInUpperCase() {
        Place region = Place.under(SWITZERLAND, PlaceStep.region("ch-ag", "Aargau"), Actor.AGENT, NOW);

        assertThat(region).extracting(Place::code, Place::parentId).containsExactly("CH-AG", PlaceFixture.SWITZERLAND);
    }

    @ParameterizedTest
    @ValueSource(strings = {"DE-BY", "CH", "CHZG", "CH-ZUGG", "CH-XX"})
    void under_regionCodeNotOfItsCountry_isRefused(String code) {
        assertThatThrownBy(() -> Place.under(SWITZERLAND, PlaceStep.region(code, "Zug"), Actor.AGENT, NOW))
                .isInstanceOf(InvalidValueException.class);
    }

    @Test
    void under_cityInCountry_skipsTheRegion() {
        Place city = Place.under(SWITZERLAND, PlaceStep.city("Cham"), Actor.AGENT, NOW);

        assertThat(city.parentId()).isEqualTo(PlaceFixture.SWITZERLAND);
    }

    @Test
    void under_districtInRegion_isRefused() {
        assertThatThrownBy(() -> Place.under(ZUG_REGION, PlaceStep.district("Oberwil"), Actor.AGENT, NOW))
                .isInstanceOf(InvalidValueException.class);
    }

    @Test
    void under_regionInCity_isRefused() {
        assertThatThrownBy(() -> Place.under(ZUG, PlaceStep.region("CH-ZG", "Zug"), Actor.AGENT, NOW))
                .isInstanceOf(InvalidValueException.class);
    }

    @Test
    void under_cityWithCode_isRefused() {
        assertThatThrownBy(() -> Place.under(
                        ZUG_REGION, new PlaceStep(null, PlaceKind.CITY, "CH-CHAM", "Cham"), Actor.AGENT, NOW))
                .isInstanceOf(InvalidValueException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {" ", "8005"})
    void under_nameWithoutLetters_isRefused(String name) {
        assertThatThrownBy(() ->
                        Place.under(ZUG_REGION, new PlaceStep(null, PlaceKind.CITY, null, name), Actor.AGENT, NOW))
                .isInstanceOf(InvalidValueException.class);
    }

    @Test
    void under_nameOf80Characters_isRefused() {
        String name = "a".repeat(Place.MAX_NAME);

        assertThatThrownBy(() ->
                        Place.under(ZUG_REGION, new PlaceStep(null, PlaceKind.CITY, null, name), Actor.AGENT, NOW))
                .isInstanceOf(InvalidValueException.class);
    }

    @Test
    void edited_newName_keepsIdAndAuthor() {
        Place renamed = ZUG.edited("Zug ZG", ZUG_REGION);

        assertThat(renamed)
                .extracting(Place::id, Place::name, Place::by)
                .containsExactly(PlaceFixture.ZUG, "Zug ZG", Actor.AGENT);
    }

    @Test
    void edited_cityMovedToCountry_standsInIt() {
        Place moved = ZUG.edited(null, SWITZERLAND);

        assertThat(moved.parentId()).isEqualTo(PlaceFixture.SWITZERLAND);
    }

    @Test
    void edited_countryRenamed_isRefused() {
        assertThatThrownBy(() -> SWITZERLAND.edited("Schweiz", ZUG_REGION)).isInstanceOf(InvalidValueException.class);
    }

    @Test
    void edited_intoItself_isRefused() {
        assertThatThrownBy(() -> ZUG.edited(null, ZUG)).isInstanceOf(InvalidValueException.class);
    }

    @Test
    void nameKey_name_isItsPlaceKey() {
        assertThat(PlaceFixture.city().withName("Zürich").build().nameKey()).isEqualTo("zurich");
    }
}
