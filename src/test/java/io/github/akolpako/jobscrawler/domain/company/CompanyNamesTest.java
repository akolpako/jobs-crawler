package io.github.akolpako.jobscrawler.domain.company;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class CompanyNamesTest {

    private static final CompanyNames NAMES = new CompanyNames(List.of("AG", "SA", "GmbH", "Ltd", "Inc", "(Schweiz)"));

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '~', textBlock = """
            Talwerk (Schweiz) AG     | TALWERK Schweiz AG
            Talwerk Schweiz AG       | Talwerk
            Example S.A.             | Example SA
            Example Ltd.             | example
            Zürich Versicherung      | Zurich Versicherung
            Hewlett-Packard          | Hewlett Packard
            Example  Bank AG         | Example Bank GmbH
            McDonald's               | McDonalds
            """)
    void same_nameWrittenDifferently_isSame(String first, String second) {
        boolean same = NAMES.same(first, second);

        assertThat(same).isTrue();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            Example Post      | Muster Post
            Post AG         | Postquelle AG
            SA Example      | Example
            Example AG Bern | Example Bern
            """)
    void same_differentNames_isNotSame(String first, String second) {
        boolean same = NAMES.same(first, second);

        assertThat(same).isFalse();
    }

    @Test
    void normalize_nameOfSuffixesOnly_keepsLastSuffix() {
        String normalized = NAMES.normalize("AG");

        assertThat(normalized).isEqualTo("ag");
    }

    @Test
    void normalize_severalSuffixes_dropsAllFromEnd() {
        String normalized = NAMES.normalize("Example (Schweiz) GmbH");

        assertThat(normalized).isEqualTo("example");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "()", "."})
    void new_suffixWithoutLetters_throws(String suffix) {
        List<String> suffixes = List.of("AG", suffix);

        assertThatThrownBy(() -> new CompanyNames(suffixes))
                .isInstanceOf(InvalidValueException.class)
                .hasMessage("Invalid company suffix: '" + suffix + "'");
    }
}
