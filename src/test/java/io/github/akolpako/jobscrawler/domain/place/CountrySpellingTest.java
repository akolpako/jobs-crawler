package io.github.akolpako.jobscrawler.domain.place;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.domain.place.CountrySpelling.Fit;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class CountrySpellingTest {

    @Nested
    class CountryAlone {

        @ParameterizedTest
        @CsvSource(delimiter = '|', textBlock = """
                Schweiz                    | CH
                Suisse                     | CH
                Svizzera                   | CH
                Швейцария                  | CH
                CH                         | CH
                Deutschland                | DE
                USA                        | US
                U.S.A.                     | US
                UK                         | GB
                The Netherlands            | NL
                Switzerland (General)      | CH
                Ganze Schweiz              | CH
                Schweizweit                | CH
                Remote, Switzerland        | CH
                Schweiz (Home Office)      | CH
                Fürstentum Liechtenstein   | LI
                Bundesrepublik Deutschland | DE
                Russian Federation         | RU
                Российская Федерация       | RU
                РФ                         | RU
                """)
        void fit_spellingOfTheCountry_isNamed(String spelling, String country) {
            Fit fit = CountrySpelling.fit(spelling, Set.of(country), true);

            assertThat(fit).isEqualTo(Fit.NAMED);
        }

        @ParameterizedTest
        @ValueSource(
                strings = {
                    "Zürich, Switzerland",
                    "Rüti, Zurich, Switzerland",
                    "Bern CH",
                    "8005 Zürich",
                    "Balzers",
                    "Aarau AG",
                    "Deutschschweiz",
                    "Suisse romande",
                    "DACH",
                    "Europe",
                    "Various locations"
                })
        void fit_moreThanTheCountry_namesMore(String spelling) {
            Fit fit = CountrySpelling.fit(spelling, Set.of("CH"), true);

            assertThat(fit).isEqualTo(Fit.NAMES_MORE);
        }

        @ParameterizedTest
        @ValueSource(strings = {"Schweiz", "Remote", "8000", "", "---"})
        void fit_countryNotNamed_isOtherCountry(String spelling) {
            Fit fit = CountrySpelling.fit(spelling, Set.of("DE"), true);

            assertThat(fit).isEqualTo(Fit.OTHER_COUNTRY);
        }

        @ParameterizedTest
        @ValueSource(strings = {"US", "GE"})
        void fit_placeNamedLikeAnotherCountry_leavesACountryOut(String country) {
            Fit fit = CountrySpelling.fit("Georgia, USA", Set.of(country), true);

            assertThat(fit).isEqualTo(Fit.COUNTRY_LEFT_OUT);
        }

        @ParameterizedTest
        @ValueSource(
                strings = {
                    "the",
                    "a",
                    "an",
                    "of",
                    "in",
                    "and",
                    "or",
                    "und",
                    "oder",
                    "der",
                    "die",
                    "das",
                    "den",
                    "dem",
                    "des",
                    "im",
                    "le",
                    "la",
                    "les",
                    "l",
                    "du",
                    "d",
                    "et",
                    "ou",
                    "en",
                    "dans",
                    "il",
                    "lo",
                    "i",
                    "gli",
                    "della",
                    "del",
                    "di",
                    "e",
                    "ed",
                    "o",
                    "nel",
                    "el",
                    "los",
                    "las",
                    "y",
                    "whole",
                    "all",
                    "entire",
                    "across",
                    "within",
                    "anywhere",
                    "everywhere",
                    "ganze",
                    "ganz",
                    "gesamte",
                    "gesamt",
                    "toute",
                    "tout",
                    "tutta",
                    "tutto",
                    "toda",
                    "todo",
                    "general",
                    "remote",
                    "hybrid",
                    "home",
                    "office",
                    "homeoffice",
                    "work",
                    "from",
                    "only",
                    "based",
                    "country",
                    "nationwide",
                    "bundesweit",
                    "landesweit",
                    "furstentum",
                    "principality",
                    "bundesrepublik"
                })
        void fit_wordThatNamesNoPlace_addsNothingToTheCountry(String word) {
            Fit fit = CountrySpelling.fit(word + " Schweiz", Set.of("CH"), true);

            assertThat(fit).isEqualTo(Fit.NAMED);
        }
    }

    @Nested
    class CountryWithWordsOnTheArrangement {

        @ParameterizedTest
        @CsvSource(delimiter = '|', textBlock = """
                Suisse (télétravail)                   | CH
                Switzerland, multiple locations        | CH
                Switzerland, remote possible           | CH
                Diverse Standorte, Schweiz             | CH
                Various locations in Switzerland       | CH
                Several sites throughout Switzerland   | CH
                Fully remote all over the country, CH  | CH
                Switzerland (100% remote work)         | CH
                Verschiedene Arbeitsorte, Deutschland  | DE
                Homeoffice möglich, Österreich         | AT
                Schweiz, mobiles Arbeiten teilweise    | CH
                Plusieurs sites, Suisse                | CH
                Télétravail possible, France           | FR
                Suisse, à distance dans tout le pays   | CH
                Italia, lavoro da remoto               | IT
                Più sedi in tutto il paese, Italia     | IT
                Svizzera (telelavoro possibile)        | CH
                España (teletrabajo)                   | ES
                Varias ubicaciones, España             | ES
                Híbrido posible en todo el país, Spain | ES
                Suisse, plusieurs lieux                | CH
                Italia, in tutto il paese              | IT
                Varias sedes, España                   | ES
                Schweiz, auch remote                   | CH
                Россия, удалённая работа               | RU
                Удаленно по всей стране, Россия        | RU
                Россия, несколько локаций              | RU
                Работа из дома, Россия                 | RU
                """)
        void fit_countryWithWordsOnTheArrangement_isNamed(String spelling, String country) {
            Fit fit = CountrySpelling.fit(spelling, Set.of(country), true);

            assertThat(fit).isEqualTo(Fit.NAMED);
        }

        @ParameterizedTest
        @ValueSource(
                strings = {
                    "Zürich, Switzerland",
                    "Remote, Basel, Schweiz",
                    "Multiple locations, Bern, Switzerland",
                    "Deutschschweiz, remote possible",
                    "Eastern Switzerland, multiple locations",
                    "Suisse romande (télétravail)",
                    "Fully, Switzerland",
                    "Mexico City",
                    "Mexico City, Mexico",
                    "Panama City",
                    "Kuwait City",
                    "Jersey City",
                    "Various regions, Switzerland"
                })
        void fit_townOrPartOfTheCountryBesideTheWords_namesMore(String spelling) {
            Fit fit = CountrySpelling.fit(spelling, Set.of("CH"), true);

            assertThat(fit).isEqualTo(Fit.NAMES_MORE);
        }

        @Test
        void fit_anotherCountryBesideTheWords_isOtherCountry() {
            Fit fit = CountrySpelling.fit("Switzerland, multiple locations", Set.of("DE"), true);

            assertThat(fit).isEqualTo(Fit.OTHER_COUNTRY);
        }

        @Test
        void fit_countryLeftOutBesideTheWords_leavesACountryOut() {
            Fit fit = CountrySpelling.fit("Schweiz, Deutschland, remote possible", Set.of("CH"), true);

            assertThat(fit).isEqualTo(Fit.COUNTRY_LEFT_OUT);
        }

        @ParameterizedTest
        @ValueSource(
                strings = {"Various locations", "Télétravail", "Diverse Standorte", "Remote possible", "Tutto il paese"
                })
        void fit_wordsWithoutACountry_namesMore(String spelling) {
            Fit fit = CountrySpelling.fit(spelling, Set.of("CH"), true);

            assertThat(fit).isEqualTo(Fit.NAMES_MORE);
        }

        @Test
        void arrangements_noneNamesATownOrARegionOfTheDirectory() {
            Map<String, List<String>> named = CountrySpelling.ARRANGEMENTS.stream()
                    .filter(word -> !directoryCountries(word).isEmpty())
                    .collect(Collectors.toMap(word -> word, CountryWithWordsOnTheArrangement::directoryCountries));

            assertThat(named).isEmpty();
        }

        @Test
        void arrangements_noTownOrRegionOfTheDirectoryReadsAsACountryBecauseOfThem() {
            Stream<String> towns = Cities.startingWith("", Set.of()).stream().flatMap(town -> town.keys().stream());
            Stream<String> regions = Arrays.stream(Locale.getISOCountries())
                    .flatMap(country -> Regions.of(country).stream())
                    .flatMap(region -> region.names().stream())
                    .flatMap(name -> PlaceKey.of(name).stream());

            List<String> takenForCountries = Stream.concat(towns, regions)
                    .filter(CountryWithWordsOnTheArrangement::hasAnArrangement)
                    .filter(key -> CountrySpelling.fit(key, Set.of(), true) != Fit.NAMES_MORE)
                    .distinct()
                    .toList();

            assertThat(takenForCountries).isEmpty();
        }

        private static boolean hasAnArrangement(String key) {
            return CountrySpelling.ARRANGEMENTS.stream()
                    .anyMatch(entry -> (" " + key + " ").contains(" " + entry + " "));
        }

        private static List<String> directoryCountries(String key) {
            Stream<String> towns = Cities.namesakes(key).stream().map(Town::country);
            Stream<String> regions = Arrays.stream(Locale.getISOCountries())
                    .filter(country ->
                            Regions.of(country).stream().anyMatch(region -> Names.named(region.names(), key)));
            return Stream.concat(towns, regions).distinct().toList();
        }
    }

    @Nested
    class SeveralCountries {

        @ParameterizedTest
        @ValueSource(strings = {"Schweiz, Deutschland", "Germany / Switzerland", "CH, DE", "Schweiz und Deutschland"})
        void fit_allAnswered_isNamed(String spelling) {
            Fit fit = CountrySpelling.fit(spelling, Set.of("CH", "DE"), true);

            assertThat(fit).isEqualTo(Fit.NAMED);
        }

        @Test
        void fit_oneOfTwoAnswered_leavesACountryOut() {
            Fit fit = CountrySpelling.fit("Schweiz, Deutschland", Set.of("CH"), true);

            assertThat(fit).isEqualTo(Fit.COUNTRY_LEFT_OUT);
        }

        @Test
        void fit_oneAnsweredCountryNotNamed_isOtherCountry() {
            Fit fit = CountrySpelling.fit("Schweiz", Set.of("CH", "DE"), true);

            assertThat(fit).isEqualTo(Fit.OTHER_COUNTRY);
        }
    }

    @Nested
    class BesidesOtherPlaces {

        @Test
        void fit_countryNamedNextToTowns_isNamed() {
            Fit fit = CountrySpelling.fit("Zürich, Genf, Deutschland", Set.of("DE"), false);

            assertThat(fit).isEqualTo(Fit.NAMED);
        }

        @Test
        void fit_countryNotNamedNextToTowns_namesMore() {
            Fit fit = CountrySpelling.fit("Zürich, Genf", Set.of("CH"), false);

            assertThat(fit).isEqualTo(Fit.NAMES_MORE);
        }
    }
}
