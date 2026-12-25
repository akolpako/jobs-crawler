package io.github.akolpako.jobscrawler.application.model;

import static io.github.akolpako.jobscrawler.domain.fixture.ModelRefFixture.anthropic;
import static io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture.HAIKU;
import static io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture.HAIKU_OLD;
import static io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture.OPUS;
import static io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture.SONNET;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.application.fake.FakeModelTables;
import io.github.akolpako.jobscrawler.application.port.out.evaluation.ModelTarget;
import io.github.akolpako.jobscrawler.application.port.out.model.CallCancel;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelTables;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture;
import io.github.akolpako.jobscrawler.domain.fixture.OfferedModelFixture;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.ApiKey;
import io.github.akolpako.jobscrawler.domain.model.ModelChoice;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.OfferedModel;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.RoleChoice;
import io.github.akolpako.jobscrawler.domain.model.TaskProblem;
import io.github.akolpako.jobscrawler.domain.model.TierChoice;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

class TaskModelsTest {

    private static final String NEW_SONNET = "claude-sonnet-5-7";
    private static final ModelChoice BALANCED = new ModelChoice.Auto(ModelTier.BALANCED);
    private static final ModelChoice BY_HAND = new ModelChoice.Manual(HAIKU_OLD, NEW_SONNET);

    private final TaskModels models = over(ModelTableFixture.create());

    @Nested
    class Tier {

        @ParameterizedTest
        @CsvSource({
            "CARD_CHECK,      claude-haiku-5-5,  claude-haiku-5-5,  claude-sonnet-5-5",
            "HARD_RULES,      claude-haiku-5-5,  claude-haiku-5-5,  claude-sonnet-5-5",
            "REJECTION_CHECK, claude-haiku-5-5,  claude-haiku-5-5,  claude-sonnet-5-5",
            "COMPANY_BRIEFS,  claude-haiku-5-5,  claude-sonnet-5-5, claude-opus-5-5",
            "RATING,          claude-haiku-5-5,  claude-sonnet-5-5, claude-opus-5-5",
            "TRANSLATION,     claude-haiku-5-5,  claude-haiku-5-5,  claude-sonnet-5-5",
            "CV_REVIEW,       claude-sonnet-5-5, claude-opus-5-5,   claude-opus-5-5",
            "CV_FIT,          claude-sonnet-5-5, claude-opus-5-5,   claude-opus-5-5",
        })
        void resolve_everyModelOffered_givesFirstOfItsList(
                AiTask task, String economy, String balanced, String quality) {
            assertThat(Stream.of(ModelTier.values())
                            .map(tier ->
                                    resolve(task, new ModelChoice.Auto(tier), offered(HAIKU, HAIKU_OLD, SONNET, OPUS))))
                    .containsExactly(
                            new TaskModel.Ready(task, anthropic(economy), null),
                            new TaskModel.Ready(task, anthropic(balanced), null),
                            new TaskModel.Ready(task, anthropic(quality), null));
        }

        @Test
        void resolve_firstNotOffered_givesNextAndNamesTheFirst() {
            assertThat(resolve(AiTask.RATING, BALANCED, offered(HAIKU, OPUS)))
                    .isEqualTo(new TaskModel.Ready(AiTask.RATING, anthropic(OPUS), SONNET));
        }

        @Test
        void resolve_providerNotAsked_countsEveryModelAsOffered() {
            assertThat(resolve(AiTask.COMPANY_BRIEFS, BALANCED, ModelLists.NOT_ASKED))
                    .isEqualTo(new TaskModel.Ready(AiTask.COMPANY_BRIEFS, anthropic(SONNET), null));
        }

        @Test
        void resolve_onlyModelWithoutPriceOffered_isBlocked() {
            assertThat(resolve(AiTask.HARD_RULES, BALANCED, offered(NEW_SONNET)))
                    .isEqualTo(new TaskModel.Blocked(
                            AiTask.HARD_RULES,
                            TaskProblem.MODEL_UNAVAILABLE,
                            "No model of the tier balanced is available to the key of Anthropic"));
        }
    }

    @Nested
    class ByHand {

        @ParameterizedTest
        @EnumSource(names = {"CARD_CHECK", "HARD_RULES", "REJECTION_CHECK", "TRANSLATION"})
        void resolve_taskOfTheSmallModel_givesIt(AiTask task) {
            assertThat(resolve(task, BY_HAND, offered(HAIKU_OLD, NEW_SONNET)))
                    .isEqualTo(new TaskModel.Ready(task, anthropic(HAIKU_OLD), null));
        }

        @ParameterizedTest
        @EnumSource(names = {"COMPANY_BRIEFS", "RATING", "CV_REVIEW", "CV_FIT"})
        void resolve_taskOfTheLargeModel_givesItWithoutAPrice(AiTask task) {
            assertThat(resolve(task, BY_HAND, offered(HAIKU_OLD, NEW_SONNET)))
                    .isEqualTo(new TaskModel.Ready(task, anthropic(NEW_SONNET), null));
        }

        @Test
        void resolve_modelNotOffered_isBlocked() {
            assertThat(resolve(AiTask.RATING, BY_HAND, offered(HAIKU, SONNET)))
                    .isEqualTo(new TaskModel.Blocked(
                            AiTask.RATING,
                            TaskProblem.MODEL_UNAVAILABLE,
                            "Model claude-sonnet-5-7 is not available to the key of Anthropic"));
        }
    }

    @Nested
    class WebSearch {

        private static final TaskModel.Blocked NO_SEARCH = new TaskModel.Blocked(
                AiTask.COMPANY_BRIEFS,
                TaskProblem.NO_WEB_SEARCH,
                "Model claude-sonnet-5-5 of Anthropic has no web search");

        private final List<OfferedModel> sonnetWithoutSearch =
                List.of(OfferedModelFixture.of(SONNET, "Claude Sonnet 5.5", "sonnet")
                        .withWebSearch(false)
                        .build());

        @Test
        void resolve_briefsWithModelThatCannotSearch_isBlocked() {
            assertThat(resolve(AiTask.COMPANY_BRIEFS, BALANCED, listOf(sonnetWithoutSearch, true)))
                    .isEqualTo(NO_SEARCH);
        }

        @Test
        void resolve_briefsWithProviderThatCannotSearch_isBlocked() {
            assertThat(resolve(AiTask.COMPANY_BRIEFS, BALANCED, listOf(List.of(offeredModel(SONNET)), false)))
                    .isEqualTo(NO_SEARCH);
        }

        @Test
        void resolve_ratingWithModelThatCannotSearch_givesIt() {
            assertThat(resolve(AiTask.RATING, BALANCED, listOf(sonnetWithoutSearch, true)))
                    .isEqualTo(new TaskModel.Ready(AiTask.RATING, anthropic(SONNET), null));
        }
    }

    @Nested
    class Target {

        private static final ApiKey KEY = new ApiKey(ModelKeyFixture.KEY);

        @Test
        void target_modelThatThinksOnlyToRate_isForcedInEveryOtherCall() {
            assertThat(models.target(anthropic(HAIKU), KEY, CallCancel.NEVER))
                    .isEqualTo(new ModelTarget(ProviderKind.ANTHROPIC, KEY, HAIKU, true, false, CallCancel.NEVER));
        }

        @Test
        void target_modelNeverForced_isNotForced() {
            assertThat(models.target(anthropic(SONNET), KEY, CallCancel.NEVER))
                    .isEqualTo(new ModelTarget(ProviderKind.ANTHROPIC, KEY, SONNET, false, false, CallCancel.NEVER));
        }

        @Test
        void target_modelOutsideTheTable_isForcedInEveryCall() {
            assertThat(models.target(anthropic(NEW_SONNET), KEY, CallCancel.NEVER))
                    .isEqualTo(new ModelTarget(ProviderKind.ANTHROPIC, KEY, NEW_SONNET, true, true, CallCancel.NEVER));
        }

        @Test
        void known_modelOutsideTheTable_isEmpty() {
            assertThat(models.known(anthropic(NEW_SONNET))).isEmpty();
        }
    }

    @Nested
    class TierOfTheSettings {

        @Test
        void tier_firstMissing_takesNextAsFallback() {
            assertThat(tier(ModelTier.BALANCED, offered(HAIKU_OLD, OPUS)))
                    .isEqualTo(new TierChoice(
                            ModelTier.BALANCED, new RoleChoice(HAIKU_OLD, HAIKU), new RoleChoice(OPUS, SONNET)));
        }

        @Test
        void tier_onlyOneRoleOffered_leavesOtherEmpty() {
            assertThat(tier(ModelTier.BALANCED, offered(HAIKU)))
                    .isEqualTo(new TierChoice(ModelTier.BALANCED, new RoleChoice(HAIKU, HAIKU), null));
        }

        @Test
        void tier_onlyModelOutsideTable_choosesNothing() {
            assertThat(tier(ModelTier.QUALITY, offered(NEW_SONNET)))
                    .isEqualTo(new TierChoice(ModelTier.QUALITY, null, null));
        }

        @Test
        void tier_noneOffered_isIncomplete() {
            assertThat(tier(ModelTier.ECONOMY, offered()).complete()).isFalse();
        }

        @Test
        void tier_tableWithoutTiers_choosesNothing() {
            TaskModels withoutTiers = over(ModelTableFixture.create().withoutTiers());

            assertThat(withoutTiers.tier(ModelTier.BALANCED, ProviderKind.ANTHROPIC, offered(HAIKU, SONNET)))
                    .isEqualTo(new TierChoice(ModelTier.BALANCED, null, null));
        }

        private TierChoice tier(ModelTier tier, ModelLists lists) {
            return models.tier(tier, ProviderKind.ANTHROPIC, lists);
        }
    }

    private TaskModel resolve(AiTask task, ModelChoice choice, ModelLists lists) {
        return models.resolve(task, ProviderKind.ANTHROPIC, choice, lists);
    }

    private static TaskModels over(ModelTableFixture table) {
        ModelTables tables = new FakeModelTables(table.build());
        return new TaskModels(tables);
    }

    private static ModelLists offered(String... ids) {
        return listOf(Stream.of(ids).map(TaskModelsTest::offeredModel).toList(), true);
    }

    private static ModelLists listOf(List<OfferedModel> offered, boolean searchesWeb) {
        return ModelLists.of(ProviderKind.ANTHROPIC, offered, searchesWeb);
    }

    private static OfferedModel offeredModel(String id) {
        return OfferedModelFixture.of(id, id, "sonnet").build();
    }
}
