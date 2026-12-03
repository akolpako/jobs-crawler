package io.github.akolpako.jobscrawler.domain.run;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.domain.fixture.RunFixture;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CardsExpectedTest {

    @ParameterizedTest
    @CsvSource({"'',      false", "5,       false", "5 3,     true", "5 0,     false", "0 5,     false", "5 3 0,   true"
    })
    void after_foundOfTheLatestSearches_expectsCardsOnlyWhenTheLastTwoFoundSome(String found, boolean expected) {
        CardsExpected cards = CardsExpected.after(searches(found));

        assertThat(cards.expected()).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({"true,  0, true", "true,  1, false", "false, 0, false"})
    void isEmptyAnswer_found_isTrueOnlyForNoCardWhereCardsWereExpected(boolean expected, int found, boolean empty) {
        assertThat(new CardsExpected(expected).isEmptyAnswer(found)).isEqualTo(empty);
    }

    private static List<Run> searches(String found) {
        List<Integer> counts = Arrays.stream(found.split(" "))
                .filter(count -> !count.isBlank())
                .map(Integer::valueOf)
                .toList();
        return IntStream.range(0, counts.size())
                .mapToObj(index -> RunFixture.collect()
                        .withFound(counts.get(index))
                        .succeeded()
                        .build())
                .toList();
    }
}
