package io.github.akolpako.jobscrawler.domain.place;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import org.junit.jupiter.api.Test;

class CitiesTest {

    @Test
    void startingWith_anotherName_findsTheCity() {
        assertThat(Cities.startingWith("genf", Set.of()))
                .anySatisfy(town -> assertThat(town)
                        .extracting(Town::name, Town::country, Town::region)
                        .containsExactly("Geneva", "CH", "CH-GE"));
    }

    @Test
    void startingWith_skippedCountry_leavesItsCitiesOut() {
        assertThat(Cities.startingWith("genf", Set.of("CH")))
                .extracting(Town::country)
                .doesNotContain("CH");
    }

    @Test
    void startingWith_smallTown_isNotKnown() {
        assertThat(Cities.startingWith("magenwil", Set.of())).isEmpty();
    }

    @Test
    void named_otherNameInItsCountry_givesTheCity() {
        assertThat(Cities.named("CH", "lucerne")).extracting(Town::name).containsExactly("Luzern");
    }

    @Test
    void namesake_cantonNamedLikeItsCity_isThatCity() {
        assertThat(Cities.namesake(Regions.byCode("CH-LU").orElseThrow()))
                .map(Town::name)
                .contains("Luzern");
    }

    @Test
    void namesake_cantonWithoutACityOfItsName_isNone() {
        assertThat(Cities.namesake(Regions.byCode("CH-VD").orElseThrow())).isEmpty();
    }

    @Test
    void namesakes_nameOfTheSameCityInAnotherScript_findsTheCitiesOfEveryCountry() {
        assertThat(Cities.namesakes("донецк")).extracting(Town::country).contains("RU", "UA");
    }

    @Test
    void isSection_districtOfACity_isTrue() {
        assertThat(Cities.named("CH", "oerlikon")).singleElement().matches(Cities::isSection);
    }

    @Test
    void isSection_town_isFalse() {
        assertThat(Cities.named("CH", "wil")).singleElement().matches(town -> !Cities.isSection(town));
    }
}
