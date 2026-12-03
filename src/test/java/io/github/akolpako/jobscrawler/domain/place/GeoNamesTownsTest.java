package io.github.akolpako.jobscrawler.domain.place;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.domain.fixture.TownFixture;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class GeoNamesTownsTest {

    private static final String MAGENWIL =
            "2659836\tMägenwil\tMaegenwil\tMaegenwil,ZRH,lu sai en,Мегенвиль,Mägenwil AG\t"
                    + "47.4\t8.2\tP\tPPL\tCH\t\tAG\t1902\t4202\t\t5025\t\t\tEurope/Zurich\t2024-01-01";

    @Test
    void parse_populatedPlace_keepsLatinNamesThatAreNoCodes() {
        assertThat(GeoNamesTowns.parse(MAGENWIL))
                .contains(TownFixture.create()
                        .withPopulation(5025)
                        .withOtherNames("Maegenwil", "Mägenwil AG")
                        .build());
    }

    @Test
    void parse_otherFeatureClass_isNoTown() {
        assertThat(GeoNamesTowns.parse(MAGENWIL.replace("\tP\tPPL\t", "\tA\tADM3\t")))
                .isEqualTo(Optional.empty());
    }
}
