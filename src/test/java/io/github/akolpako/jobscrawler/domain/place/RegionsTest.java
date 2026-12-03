package io.github.akolpako.jobscrawler.domain.place;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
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

    @Test
    void ofAdmin1_noNumber_isNoRegion() {
        assertThat(Regions.ofAdmin1("SG", "")).isEmpty();
    }
}
