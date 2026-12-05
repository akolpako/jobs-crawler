package io.github.akolpako.jobscrawler.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture;
import java.math.BigDecimal;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class ModelTableCostsTest {

    private static final ModelTable TABLE = ModelTableFixture.create().build();

    static Stream<Arguments> costsOfTheDesign() {
        return Stream.of(
                Arguments.of(ModelTableFixture.HAIKU, "0.0200", "0.0380", "0.0120", "0.6400"),
                Arguments.of(ModelTableFixture.SONNET, "0.4000", "0.7600", "0.2400", "1.4000"),
                Arguments.of(ModelTableFixture.OPUS, "0.8000", "1.5200", "0.4800", "2.2000"));
    }

    @ParameterizedTest
    @MethodSource("costsOfTheDesign")
    void costs_profileOfTheDesign_matchesItsNumbers(
            String model, String filter, String translation, String rating, String briefs) {
        StepCosts costs = TABLE.costs(TABLE.find(model).orElseThrow());

        assertThat(costs)
                .isEqualTo(new StepCosts(
                        new BigDecimal(filter),
                        new BigDecimal(translation),
                        new BigDecimal(rating),
                        new BigDecimal(briefs)));
    }

    @ParameterizedTest
    @MethodSource("tokensAndPrice")
    void priceFor_promptLength_takesLongPricesOnlyAboveThreshold(long promptTokens, String input) {
        TokenPrice price = TABLE.find(ModelTableFixture.HAIKU).orElseThrow().priceFor(promptTokens);

        assertThat(price.input()).isEqualByComparingTo(input);
    }

    static Stream<Arguments> tokensAndPrice() {
        return Stream.of(Arguments.of(100_000L, "0.10"), Arguments.of(100_001L, "0.50"));
    }
}
