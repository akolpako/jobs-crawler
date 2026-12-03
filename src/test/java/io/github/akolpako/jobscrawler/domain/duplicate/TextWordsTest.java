package io.github.akolpako.jobscrawler.domain.duplicate;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class TextWordsTest {

    @Test
    void of_givesKeysWithSpansInTheOriginal() {
        List<Word> words = TextWords.of("Wir, in Zürich!");

        assertThat(words).containsExactly(new Word("wir", 0, 3), new Word("in", 5, 7), new Word("zurich", 8, 14));
    }

    @Test
    void of_decomposedAccent_staysInsideTheWord() {
        List<Word> words = TextWords.of("München Mü");

        assertThat(words).containsExactly(new Word("munchen", 0, 8), new Word("mu", 9, 12));
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {
                "Straße ÉCOLE         | straße ecole",
                "eﬃcient            | efficient",
                "½ day                | 1 2 day",
                "C++/Java, 80%        | c java 80"
            })
    void keys_matchTheComparison(String text, String expected) {
        List<String> keys = TextWords.keys(text);

        assertThat(String.join(" ", keys)).isEqualTo(expected);
    }
}
