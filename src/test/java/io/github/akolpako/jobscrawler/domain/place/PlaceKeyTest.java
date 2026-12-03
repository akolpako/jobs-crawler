package io.github.akolpako.jobscrawler.domain.place;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class PlaceKeyTest {

    private static final String MUMBAI = "मुंबई";
    private static final String MUMBAI_WITHOUT_SIGNS = "मबई";

    @ParameterizedTest
    @ValueSource(strings = {"Zürich", "Zurich", "ZÜRICH", "8005 Zürich", " zurich ", "Zürich."})
    void of_spellingsOfZurich_giveOneKey(String raw) {
        assertThat(PlaceKey.of(raw)).contains("zurich");
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "Straße|strasse",
                "Genève|geneve",
                "Zürich-Oerlikon|zurich oerlikon",
                "Luzern / hybrid|luzern hybrid",
                "Bern, Luzern und Zürich|bern luzern und zurich",
                "Pfaeffikon (Summelenweg)|pfaeffikon summelenweg",
                "2605 Sonceboz|sonceboz",
                "Łódź|łodz"
            })
    void of_latinWithMarksAndPunctuation_dropsMarksAndPunctuation(String raw, String key) {
        assertThat(PlaceKey.of(raw)).contains(key);
    }

    @Test
    void of_devanagari_keepsItsSigns() {
        assertThat(PlaceKey.of(MUMBAI)).contains(MUMBAI);
    }

    @Test
    void of_devanagariWithoutSigns_isAnotherKey() {
        assertThat(PlaceKey.of(MUMBAI_WITHOUT_SIGNS)).isNotEqualTo(PlaceKey.of(MUMBAI));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "8005", " - "})
    void of_noLetter_isEmpty(String raw) {
        assertThat(PlaceKey.of(raw)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"8005 Zürich", "Straße", MUMBAI, "İstanbul", "ﬁnale", "Ǆemal"})
    void of_key_isItsOwnKey(String raw) {
        String key = PlaceKey.of(raw).orElseThrow();

        assertThat(PlaceKey.of(key)).contains(key);
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "Rüti, Zurich, Switzerland|ruti",
                "Zurich, Zurich, Switzerland;Bern, Bern, Switzerland|zurich",
                "Zug;Baar|zug",
                "Zug|zug"
            })
    void firstOf_severalParts_keysThePartBeforeTheFirstComma(String raw, String key) {
        assertThat(PlaceKey.firstOf(raw)).contains(key);
    }
}
