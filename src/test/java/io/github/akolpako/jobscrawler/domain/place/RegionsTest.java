package io.github.akolpako.jobscrawler.domain.place;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RegionsTest {

    @Test
    void byCode_canton_hasItsNamesInEnglishGermanAndFrenchWithoutTheKind() {
        assertThat(Regions.byCode("ch-lu"))
                .get()
                .isEqualTo(new KnownRegion("CH-LU", "Lucerne", List.of("Lucerne", "Luzern")));
    }

    @Test
    void of_switzerland_hasItsTwentySixCantons() {
        assertThat(Regions.of("CH")).hasSize(26).extracting(KnownRegion::code).contains("CH-AG", "CH-ZH");
    }

    @Test
    void exists_secondLevelOrInventedCode_isNoRegion() {
        assertThat(Regions.exists("CH-XX")).isFalse();
    }

    @Test
    void startingWith_germanName_findsTheCanton() {
        assertThat(Regions.startingWith("waadt")).extracting(KnownRegion::code).containsExactly("CH-VD");
    }

    @ParameterizedTest
    @CsvSource({"CH, AG, CH-AG", "GB, ENG, GB-ENG", "DE, 01, DE-BW", "DE, 16, DE-BE", "AT, 09, AT-9"})
    void ofAdmin1_numberOfGeoNames_isTheIsoRegion(String country, String admin1, String code) {
        assertThat(Regions.ofAdmin1(country, admin1)).contains(code);
    }

    @ParameterizedTest
    @CsvSource({
        "29, ES-MD", "56, ES-CT", "60, ES-VC", "59, ES-PV", "51, ES-AN", "52, ES-AR", "34, ES-AS", "07, ES-IB",
        "53, ES-CN", "39, ES-CB", "55, ES-CL", "54, ES-CM", "57, ES-EX", "58, ES-GA", "27, ES-RI", "31, ES-MC",
        "32, ES-NC", "CE, ES-CE", "ML, ES-ML"
    })
    void ofAdmin1_spain_isTheIsoRegion(String admin1, String code) {
        assertThat(Regions.ofAdmin1("ES", admin1)).contains(code);
    }

    @ParameterizedTest
    @CsvSource({
        "01, RU-AD", "03, RU-AL", "12, RU-CE", "19, RU-IN", "24, RU-KL", "27, RU-KC", "29, RU-KEM", "31, RU-KK",
        "45, RU-ME", "46, RU-MO", "47, RU-MOS", "51, RU-NIZ", "66, RU-SPE", "79, RU-TY", "87, RU-YAN", "93, RU-ZAB",
        "04, RU-ALT", "48, RU-MOW", "73, RU-TA"
    })
    void ofAdmin1_russia_isTheIsoRegion(String admin1, String code) {
        assertThat(Regions.ofAdmin1("RU", admin1)).contains(code);
    }

    @Test
    void startingWith_russianName_findsTheRegionOfRussia() {
        assertThat(Regions.startingWith(PlaceKey.of("Московская обл").orElseThrow()))
                .extracting(KnownRegion::code)
                .containsExactly("RU-MOS");
    }

    @Test
    void startingWith_spanishName_findsTheRegionOfSpain() {
        assertThat(Regions.startingWith("cataluna"))
                .extracting(KnownRegion::code)
                .containsExactly("ES-CT");
    }

    @Test
    void byCode_nameWithAFootnoteInCldr_isWithoutIt() {
        assertThat(Regions.byCode("ES-RI"))
                .get()
                .satisfies(region -> assertThat(region.name()).isEqualTo("La Rioja"))
                .extracting(KnownRegion::names, InstanceOfAssertFactories.list(String.class))
                .contains("La Rioja")
                .noneMatch(name -> name.matches(".*[\\u00B9\\u00B2\\u00B3\\u2070-\\u2079].*"));
    }

    @Test
    void byCode_regionOfAnotherCountry_hasNoSpanishName() {
        assertThat(Regions.byCode("DE-BY"))
                .get()
                .isEqualTo(new KnownRegion("DE-BY", "Bavaria", List.of("Bavaria", "Bayern", "Bavière")));
    }

    @Test
    void ofAdmin1_noNumber_isNoRegion() {
        assertThat(Regions.ofAdmin1("SG", "")).isEmpty();
    }
}
