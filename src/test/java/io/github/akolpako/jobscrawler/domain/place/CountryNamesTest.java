package io.github.akolpako.jobscrawler.domain.place;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class CountryNamesTest {

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "Switzerland|CH",
                "Schweiz|CH",
                "Suisse|CH",
                "SVIZZERA|CH",
                "Deutschland|DE",
                "Germany|DE",
                "Россия|RU",
                "Russian Federation|RU",
                "Российская Федерация|RU",
                "РФ|RU"
            })
    void codeOf_nameInAnyLanguage_givesCode(String name, String code) {
        assertThat(CountryNames.codeOf(name)).contains(code);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Zug", "AG", "CH", "Switzerland (General)"})
    void codeOf_noCountryName_isEmpty(String name) {
        assertThat(CountryNames.codeOf(name)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Rüti, Zurich, Switzerland", "Zollikofen, Schweiz", "Switzerland"})
    void namedIn_countryAtTheEnd_givesIt(String spelling) {
        assertThat(CountryNames.namedIn(spelling)).containsExactly("CH");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Kazan, Russian Federation", "Казань, Российская Федерация", "Москва, РФ"})
    void namedIn_otherNameAtTheEnd_givesIt(String spelling) {
        assertThat(CountryNames.namedIn(spelling)).containsExactly("RU");
    }

    @Test
    void namedIn_placesInTwoCountries_givesBoth() {
        assertThat(CountryNames.namedIn("Basel, Switzerland;Lörrach, Germany")).containsExactly("CH", "DE");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Bern, Luzern und Zürich", "Dättwil AG", "Zürich"})
    void namedIn_noCountry_isEmpty(String spelling) {
        assertThat(CountryNames.namedIn(spelling)).isEmpty();
    }

    @Test
    void startingWith_germanName_givesTheCodeWithTheNameThatMatched() {
        assertThat(CountryNames.startingWith("schweiz")).containsEntry("CH", "Schweiz");
    }

    @Test
    void startingWith_englishNameMatches_givesTheEnglishName() {
        assertThat(CountryNames.startingWith("switz")).containsEntry("CH", "Switzerland");
    }
}
