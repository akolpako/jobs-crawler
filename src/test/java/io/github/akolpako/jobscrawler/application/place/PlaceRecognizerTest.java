package io.github.akolpako.jobscrawler.application.place;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.application.fake.FakeTownRepository;
import io.github.akolpako.jobscrawler.application.place.Recognition.Ambiguous;
import io.github.akolpako.jobscrawler.application.place.Recognition.Found;
import io.github.akolpako.jobscrawler.application.place.Recognition.NotFound;
import io.github.akolpako.jobscrawler.domain.fixture.TownFixture;
import io.github.akolpako.jobscrawler.domain.place.Cities;
import io.github.akolpako.jobscrawler.domain.place.PlaceKey;
import io.github.akolpako.jobscrawler.domain.place.Town;
import java.time.Instant;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PlaceRecognizerTest {

    private static final Instant NOW = Instant.parse("2026-11-23T08:00:00Z");

    private final FakeTownRepository towns = new FakeTownRepository();

    private String answer(String spelling, String countries) {
        Set<String> codes = Stream.of(countries.split(" ")).collect(Collectors.toSet());
        return switch (new PlaceRecognizer(new PlaceDirectory(towns)).recognize(spelling, codes)) {
            case Found(DirectoryPlace place, Recognition.Rule rule) -> rule + " " + place.name();
            case Ambiguous(var candidates) ->
                "ambiguous " + candidates.stream().map(DirectoryPlace::name).collect(Collectors.joining(", "));
            case NotFound() -> "not found";
        };
    }

    private void downloaded(String country, String spelling, Town... villages) {
        String key = PlaceKey.of(spelling).orElseThrow();
        towns.ready(
                country,
                NOW,
                Stream.concat(Cities.named(country, key).stream(), Stream.of(villages))
                        .toArray(Town[]::new));
    }

    private static Town village(String id, String name, String country) {
        return TownFixture.create()
                .withId(id)
                .withName(name)
                .withCountry(country)
                .withRegion(null)
                .withPopulation(120)
                .build();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            RU    | Москва                | LARGE_CITY Moscow
            RU    | Moscow                | LARGE_CITY Moscow
            RU    | Санкт-Петербург       | LARGE_CITY Saint Petersburg
            RU    | Омск                  | LARGE_CITY Omsk
            RU    | Томск                 | LARGE_CITY Tomsk
            CH    | Zürich                | LARGE_CITY Zürich
            CH    | 8005 Zürich           | LARGE_CITY Zürich
            CH    | Genf                  | LARGE_CITY Geneva
            CH    | 1201 Genève           | LARGE_CITY Geneva
            CH    | Berne                 | LARGE_CITY Bern
            RU    | Казань                | LARGE_CITY Kazan
            CH DE | Berlin                | LARGE_CITY Berlin
            RU    | Ленинградская область | REGION Leningrad
            CH    | Aargau                | REGION Aargau
            CH    | Vaud                  | REGION Vaud
            RU    | Берлин                | not found
            RU    | Минск                 | not found
            RU    | Россия                | not found
            CH    | Schweiz               | not found
            CH    | Remote, Switzerland   | not found
            CH    | Zürich; Bern          | not found
            CH    | Musterdorf            | not found
            CH    | Berlin                | not found
            CH    | Zürich, Schweiz       | not found
            CH    | Zürich, Zürich        | not found
            CH    | Zürich oder Bern      | not found
            CH    | Zürich und Umgebung   | not found
            CH    | Stadt Zürich          | not found
            CH    | Geneva, Zurich        | not found
            CH    | Switzerland (General) | not found
            CH    | Oerlikon              | ambiguous Zürich (Kreis 11) / Oerlikon
            RU    | Куйбышев              | ambiguous Samara, Kuybyshev
            RU    | Донецк                | ambiguous Donetsk
            RU    | Железногорск          | ambiguous Zheleznogorsk, Zheleznogorsk
            RU    | Киров                 | ambiguous Kirov, Kirov
            RU    | Омская область        | ambiguous Omsk
            CH    | Freiburg              | ambiguous Fribourg
            CH    | Baden                 | ambiguous Baden
            CH    | Wil                   | ambiguous Wil
            CH    | Luzern                | ambiguous Luzern
            """)
    void recognize_townsNotDownloaded_choosesOnlyLargeCitiesAndRegions(
            String countries, String spelling, String answer) {
        assertThat(answer(spelling, countries)).isEqualTo(answer);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            RU | Санкт-Петербург | LARGE_CITY Saint Petersburg
            CH | Zürich          | LARGE_CITY Zürich
            CH | Wil             | ONLY_TOWN Wil
            CH | Luzern          | ONLY_TOWN Luzern
            CH | Zug             | ONLY_TOWN Zug
            CH | Soleure         | ONLY_TOWN Solothurn
            CH | Buchs           | ambiguous Buchs, Buchs
            CH | 9470 Buchs      | ambiguous Buchs, Buchs
            CH | Aargau          | REGION Aargau
            RU | Донецк          | ambiguous Donetsk
            RU | Железногорск    | ambiguous Zheleznogorsk, Zheleznogorsk
            RU | Киров           | ambiguous Kirov, Kirov
            CH | Freiburg        | ambiguous Fribourg
            CH | Baden           | ambiguous Baden
            CH | Oerlikon        | ambiguous Zürich (Kreis 11) / Oerlikon
            RU | Куйбышев        | ambiguous Samara, Kuybyshev
            """)
    void recognize_townsDownloaded_choosesTheOnlyTownToo(String country, String spelling, String answer) {
        downloaded(country, spelling);

        assertThat(answer(spelling, country)).isEqualTo(answer);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            RU | Москва | LARGE_CITY Moscow
            CH | Wil    | ambiguous Wil, Wil, Wil
            RU | Берлин | ambiguous Берлин, Берлин
            """)
    void recognize_villagesOfTheNameDownloaded_competeOnlyWithSmallTowns(
            String country, String spelling, String answer) {
        downloaded(country, spelling, village("9000001", spelling, country), village("9000002", spelling, country));

        assertThat(answer(spelling, country)).isEqualTo(answer);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            Musterdorf | ONLY_TOWN Wil
            Wil        | ambiguous Wil, Wil
            """)
    void recognize_twoCountriesDownloaded_comparesTheTownsOfBoth(String germanVillage, String answer) {
        downloaded("CH", "Wil");
        downloaded("DE", "Wil", village("9000001", germanVillage, "DE"));

        assertThat(answer("Wil", "CH DE")).isEqualTo(answer);
    }

    @ParameterizedTest
    @CsvSource({"CH, ONLY_TOWN Wil", "CH DE, ambiguous Wil"})
    void recognize_oneCountryDownloaded_waitsForTheOthers(String countries, String answer) {
        downloaded("CH", "Wil");

        assertThat(answer("Wil", countries)).isEqualTo(answer);
    }

    @Test
    void recognize_noCountryOfSearch_findsNothing() {
        assertThat(new PlaceRecognizer(new PlaceDirectory(towns)).recognize("Zürich", Set.of()))
                .isEqualTo(new NotFound());
    }
}
