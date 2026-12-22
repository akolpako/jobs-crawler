package io.github.akolpako.jobscrawler.adapter.out.model;

import static org.assertj.core.api.Assertions.assertThat;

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
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import tools.jackson.databind.json.JsonMapper;

class ModelTableTest {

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
    void everyTier_fillsBothRoles(ModelTier tier) {
        TierModels models = ANTHROPIC.tier(tier);

        assertThat(List.of(models.small(), models.large()))
                .allSatisfy(ids -> assertThat(ids).isNotEmpty());
    }

    @ParameterizedTest
    @EnumSource(ModelTier.class)
    void everyList_hasTargetPredecessorAndNeighbour(ModelTier tier) {
        TierModels models = ANTHROPIC.tier(tier);

        assertThat(List.of(models.small(), models.large()))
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
    void forcedToolChoice_isOffForModelsThatAlwaysThink() {
        assertThat(ANTHROPIC.models())
                .filteredOn(model -> !model.forcedToolChoice())
                .extracting(KnownModel::id)
                .containsExactlyInAnyOrder(
                        "claude-sonnet-5-6", "claude-sonnet-5-5", "claude-opus-5-6", "claude-opus-5-5");
    }

    @Test
    void balanced_estimatesAFirstAndALaterRun() {
        StepCosts small = ANTHROPIC.costs(ANTHROPIC.find("claude-haiku-5-5").orElseThrow());
        StepCosts large = ANTHROPIC.costs(ANTHROPIC.find("claude-sonnet-5-5").orElseThrow());
        BigDecimal steps = small.filter().add(small.translation()).add(large.rating());

        assertThat(steps.add(large.briefs())).isEqualByComparingTo("3.698");
        assertThat(steps.add(large.laterBriefs())).isEqualByComparingTo("2.088");
    }

    private static Set<String> idsOfTiers() {
        return ANTHROPIC.tiers().values().stream()
                .flatMap(models -> Stream.concat(models.small().stream(), models.large().stream()))
                .collect(Collectors.toSet());
    }
}
