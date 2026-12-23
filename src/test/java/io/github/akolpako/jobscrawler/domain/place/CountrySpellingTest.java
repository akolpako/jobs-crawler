package io.github.akolpako.jobscrawler.domain.place;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.domain.place.CountrySpelling.Fit;
import java.util.Set;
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
