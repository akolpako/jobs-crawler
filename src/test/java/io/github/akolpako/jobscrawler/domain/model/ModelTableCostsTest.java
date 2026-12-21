package io.github.akolpako.jobscrawler.domain.model;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture;
import java.math.BigDecimal;
import java.util.function.Function;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class ModelTableCostsTest {

    private static final ModelTable TABLE = ModelTableFixture.create().build();

    static Stream<Arguments> costsOfTheDesign() {
        return Stream.of(
                Arguments.of(ModelTableFixture.HAIKU, "0.0200", "0.0380", "0.0120", "0.7680", "0.3200"),
                Arguments.of(ModelTableFixture.SONNET, "0.4000", "0.7600", "0.2400", "1.6800", "0.7000"),
                Arguments.of(ModelTableFixture.OPUS, "0.8000", "1.5200", "0.4800", "2.6400", "1.1000"));
    }

    @ParameterizedTest
    @MethodSource("costsOfTheDesign")
    void costs_profileOfTheDesign_matchesItsNumbers(
            String model, String filter, String translation, String rating, String briefs, String laterBriefs) {
        StepCosts costs = TABLE.costs(TABLE.find(model).orElseThrow());

        assertThat(costs)
                .isEqualTo(new StepCosts(
                        new BigDecimal(filter),
                        new BigDecimal(translation),
                        new BigDecimal(rating),
                        new BigDecimal(briefs),
                        new BigDecimal(laterBriefs)));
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

    static Stream<Arguments> unitsOfTheDesign() {
        return Stream.of(
                Arguments.of(
                        ModelTableFixture.HAIKU, (Function<CostProfile, StepTokens>) CostProfile::filter, "0.0002"),
                Arguments.of(
                        ModelTableFixture.HAIKU,
                        (Function<CostProfile, StepTokens>) CostProfile::translation,
                        "0.0010"),
                Arguments.of(
                        ModelTableFixture.SONNET, (Function<CostProfile, StepTokens>) CostProfile::rating, "0.0060"),
                Arguments.of(ModelTableFixture.OPUS, (Function<CostProfile, StepTokens>) CostProfile::brief, "0.1100"));
    }

    @ParameterizedTest
    @MethodSource("unitsOfTheDesign")
    void unitCost_stepOfTheProfile_costsOneVacancyOfIt(
            String model, Function<CostProfile, StepTokens> step, String expected) {
        assertThat(TABLE.unitCost(model, step.apply(TABLE.profile()))).contains(new BigDecimal(expected));
    }

    @Test
    void unitCost_modelNotInTable_isEmpty() {
        assertThat(TABLE.unitCost("claude-sonnet-5-7", TABLE.profile().rating()))
                .isEmpty();
    }
}
