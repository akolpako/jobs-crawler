package io.github.akolpako.jobscrawler.domain.duplicate;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class DuplicateKeyTest {

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "Senior Java Engineer (m/w/d) 80-100%  | senior java engineer",
                "Senior Java Engineer 100%             | senior java engineer",
                "Senior Java Engineer m/f/d            | senior java engineer",
                "Senior Java Engineer [Payments]       | senior java engineer",
                "Développeur Java Senior               | developpeur java senior",
                "Senior Java-Engineer                  | senior java engineer"
            })
    void title_dressing_isLeftOut(String role, String expected) {
        String title = DuplicateKey.title(role);

        assertThat(title).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "8005 Zürich                  | zurich",
                "Zurich, Zurich, Switzerland  | zurich",
                "Bern                         | bern"
            })
    void city_postalCodeAndRegion_areLeftOut(String city, String expected) {
        String key = DuplicateKey.city(city);

        assertThat(key).isEqualTo(expected);
    }

    @Test
    void city_none_isEmpty() {
        String key = DuplicateKey.city(null);

        assertThat(key).isEmpty();
    }
}
