package io.github.akolpako.jobscrawler.domain.place;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.domain.fixture.TownFixture;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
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

    @Test
    void read_townsOfSpain_haveTheirRegion() throws IOException {
        List<Town> towns = townsOf("ES");

        assertThat(towns)
                .hasSize(1482)
                .allSatisfy(town -> assertThat(town.region()).startsWith("ES-"));
        assertThat(towns)
                .filteredOn(town -> town.name().equals("Madrid"))
                .singleElement()
                .extracting(Town::region)
                .isEqualTo("ES-MD");
    }

    private static List<Town> townsOf(String country) throws IOException {
        List<Town> towns = new ArrayList<>();
        try (InputStream zip = GeoNamesTownsTest.class.getResourceAsStream("/places/towns/" + country + ".zip")) {
            GeoNamesTowns.read(Objects.requireNonNull(zip), 500, towns::addAll);
        }
        return towns;
    }
}
