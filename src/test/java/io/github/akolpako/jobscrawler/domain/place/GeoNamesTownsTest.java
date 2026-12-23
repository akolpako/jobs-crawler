package io.github.akolpako.jobscrawler.domain.place;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import io.github.akolpako.jobscrawler.domain.fixture.TownFixture;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.Test;

class GeoNamesTownsTest {

    private static final String CITIES = "/places/geonames/cities5000.zip";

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
    void parse_placeOfRussia_keepsCyrillicNamesToo() {
        assertThat(GeoNamesTowns.parse(MAGENWIL.replace("\tCH\t\tAG\t", "\tRU\t\t47\t")))
                .get()
                .extracting(Town::otherNames, InstanceOfAssertFactories.list(String.class))
                .containsExactly("Maegenwil", "Мегенвиль", "Mägenwil AG");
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

    @Test
    void read_townsOfRussiaInTheJar_haveTheirRegion() throws IOException {
        List<Town> towns = townsIn(CITIES).stream()
                .filter(town -> town.country().equals("RU"))
                .toList();

        assertThat(towns)
                .isNotEmpty()
                .allSatisfy(town -> assertThat(town.region()).startsWith("RU-"));
        assertThat(towns)
                .filteredOn(town -> List.of("Khimki", "Balashikha", "Saint Petersburg", "Nizhniy Novgorod")
                        .contains(town.name()))
                .extracting(Town::name, Town::region)
                .containsExactlyInAnyOrder(
                        tuple("Khimki", "RU-MOS"),
                        tuple("Balashikha", "RU-MOS"),
                        tuple("Saint Petersburg", "RU-SPE"),
                        tuple("Nizhniy Novgorod", "RU-NIZ"));
    }

    private static List<Town> townsOf(String country) throws IOException {
        return townsIn("/places/towns/" + country + ".zip");
    }

    private static List<Town> townsIn(String resource) throws IOException {
        List<Town> towns = new ArrayList<>();
        try (InputStream zip = GeoNamesTownsTest.class.getResourceAsStream(resource)) {
            GeoNamesTowns.read(Objects.requireNonNull(zip), 500, towns::addAll);
        }
        return towns;
    }

    @Test
    void readDetails_sectionOfACityAndATown_tellsThemApartWithTheirNamesInOtherScripts() throws IOException {
        List<GeoNamesTowns.Details> details = new ArrayList<>();

        GeoNamesTowns.readDetails(
                zipped(MAGENWIL, MAGENWIL.replace("2659836", "9000001").replace("\tPPL\t", "\tPPLX\t")), details::add);

        assertThat(details)
                .containsExactly(
                        new GeoNamesTowns.Details("2659836", false, List.of("Мегенвиль")),
                        new GeoNamesTowns.Details("9000001", true, List.of("Мегенвиль")));
    }

    private static InputStream zipped(String... rows) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("CH.txt"));
            zip.write(String.join("\n", rows).getBytes(StandardCharsets.UTF_8));
        }
        return new ByteArrayInputStream(bytes.toByteArray());
    }
}
