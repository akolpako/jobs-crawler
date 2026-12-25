package io.github.akolpako.jobscrawler.adapter.out.model;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.Effort;
import io.github.akolpako.jobscrawler.domain.model.KnownModel;
import io.github.akolpako.jobscrawler.domain.model.ModelTable;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.StepCosts;
import io.github.akolpako.jobscrawler.domain.model.TierModels;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import tools.jackson.databind.json.JsonMapper;

class ModelTableTest {

    private static final BigDecimal MEASURED_PER_100 = new BigDecimal("6.52");
    private static final BigDecimal FIFTEEN_PERCENT_ABOVE = new BigDecimal("1.15");
    private static final ModelTable ANTHROPIC = new ModelTableResources(
                    JsonMapper.builder().build())
            .table(ProviderKind.ANTHROPIC)
            .orElseThrow();

    @Test
    void everyIdOfTiers_hasPrice() {
        assertThat(idsOfTiers())
                .allSatisfy(id -> assertThat(ANTHROPIC.find(id)).as(id).isPresent());
    }

    @ParameterizedTest
    @EnumSource(ModelTier.class)
    void everyTier_fillsEveryTask(ModelTier tier) {
        TierModels models = ANTHROPIC.tier(tier);

        assertThat(models.tasks()).containsOnlyKeys(AiTask.values());
        assertThat(models.tasks().values()).allSatisfy(ids -> assertThat(ids).isNotEmpty());
    }

    @ParameterizedTest
    @EnumSource(ModelTier.class)
    void everyList_hasTargetPredecessorAndNeighbour(ModelTier tier) {
        TierModels models = ANTHROPIC.tier(tier);

        assertThat(models.tasks().values())
                .allSatisfy(ids -> assertThat(ids).hasSize(3).doesNotHaveDuplicates());
    }

    @Test
    void everyPricedModel_isInListsOrIgnored() {
        Set<String> placed = idsOfTiers();

        assertThat(ANTHROPIC.models())
                .extracting(KnownModel::id)
                .allSatisfy(id -> assertThat(
                                placed.contains(id) || ANTHROPIC.ignored().containsKey(id))
                        .as(id)
                        .isTrue());
    }

    @Test
    void ignored_haveReasons() {
        assertThat(ANTHROPIC.ignored().values())
                .allSatisfy(reason -> assertThat(reason).isNotBlank());
    }

    @Test
    void dateAndPageOfPrices_areSet() {
        assertThat(ANTHROPIC.pricesUrl().toString()).startsWith("https://");
        assertThat(ANTHROPIC.pricesAsOf()).isNotNull();
    }

    @Test
    void ratingForcedToolChoice_differsFromTheOtherCallsForHaiku55Alone() {
        assertThat(ANTHROPIC.models())
                .filteredOn(model -> model.ratingForcedToolChoice() != model.forcedToolChoice())
                .singleElement()
                .satisfies(model -> {
                    assertThat(model.id()).isEqualTo("claude-haiku-5-5");
                    assertThat(model.ratingForcedToolChoice()).isFalse();
                });
    }

    @Test
    void forcedToolChoice_isOffForModelsThatAlwaysThink() {
        assertThat(ANTHROPIC.models())
                .filteredOn(model -> !model.forcedToolChoice())
                .extracting(KnownModel::id)
                .containsExactlyInAnyOrder(
                        "claude-sonnet-5-6", "claude-sonnet-5-5", "claude-opus-5-6", "claude-opus-5-5");
    }

    @Test
    void balanced_estimatesAFirstAndALaterRun() {
        StepCosts small = balancedSmall();
        StepCosts large = balancedLarge();
        BigDecimal steps = small.filter().add(small.translation()).add(large.rating());

        assertThat(steps.add(large.briefs())).isEqualByComparingTo("7.366");
        assertThat(steps.add(large.laterBriefs())).isEqualByComparingTo("3.801");
    }

    @Test
    void balanced_firstRun_costsTheMeasuredPriceOrLittleMore() {
        StepCosts small = balancedSmall();
        StepCosts large = balancedLarge();

        assertThat(small.filter().add(small.translation()).add(large.rating()).add(large.briefs()))
                .isBetween(MEASURED_PER_100, MEASURED_PER_100.multiply(FIFTEEN_PERCENT_ABOVE));
        assertThat(large.rating()).isBetween(new BigDecimal("1.33"), new BigDecimal("2.00"));
        assertThat(large.briefs()).isBetween(new BigDecimal("4.70"), new BigDecimal("5.45"));
    }

    private static StepCosts balancedSmall() {
        return ANTHROPIC.costs(ANTHROPIC.find("claude-haiku-5-5").orElseThrow());
    }

    private static StepCosts balancedLarge() {
        return ANTHROPIC.costs(ANTHROPIC.find("claude-sonnet-5-5").orElseThrow());
    }

    private static Set<String> idsOfTiers() {
        return ANTHROPIC.tiers().values().stream()
                .flatMap(models -> models.tasks().values().stream())
                .flatMap(List::stream)
                .collect(Collectors.toSet());
    }

    @ParameterizedTest
    @CsvSource({
        "claude-haiku-5-5,          MEDIUM",
        "claude-sonnet-5-6,         MEDIUM",
        "claude-opus-5-6,           MEDIUM",
        "claude-opus-5-5,           MEDIUM",
        "claude-sonnet-5-5,         HIGH",
        "claude-sonnet-5,           HIGH",
        "claude-opus-5,             HIGH",
    })
    void efforts_modelWithLevels_areFiveWithTheDefaultOfTheProvider(String id, Effort expected) {
        KnownModel model = ANTHROPIC.find(id).orElseThrow();

        assertThat(model.efforts()).containsExactly(Effort.LOW, Effort.MEDIUM, Effort.HIGH, Effort.XHIGH, Effort.MAX);
        assertThat(model.defaultEffort()).isEqualTo(expected);
    }

    @Test
    void efforts_haiku45_hasNone() {
        KnownModel model = ANTHROPIC.find("claude-haiku-4-5-20251001").orElseThrow();

        assertThat(model.efforts()).isEmpty();
        assertThat(model.defaultEffort()).isNull();
    }
}
