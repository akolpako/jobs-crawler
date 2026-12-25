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
import io.github.akolpako.jobscrawler.domain.fixture.AiSettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture;
import io.github.akolpako.jobscrawler.domain.fixture.OfferedModelFixture;
import io.github.akolpako.jobscrawler.domain.model.AiSettings;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.ApiKey;
import io.github.akolpako.jobscrawler.domain.model.Effort;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.OfferedModel;
import io.github.akolpako.jobscrawler.domain.model.ProviderAccess;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.RoleChoice;
import io.github.akolpako.jobscrawler.domain.model.TaskChoice;
import io.github.akolpako.jobscrawler.domain.model.TaskProblem;
import io.github.akolpako.jobscrawler.domain.model.TierChoice;
import java.util.List;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

class TaskModelsTest {

    private static final String NEW_SONNET = "claude-sonnet-5-7";
    private static final AiSettings BALANCED = AiSettings.preset(ModelTier.BALANCED);
    private static final AiSettings BY_HAND = AiSettingsFixture.create()
            .withModels(HAIKU_OLD, NEW_SONNET)
            .withBriefs(true)
            .build();

    private final TaskModels models = over(ModelTableFixture.create());

    @Nested
    class Tier {

        @ParameterizedTest
        @CsvSource({
            "CARD_CHECK,      claude-haiku-5-5,  MEDIUM, claude-haiku-5-5,  MEDIUM, claude-sonnet-5-5, HIGH",
            "HARD_RULES,      claude-haiku-5-5,  MEDIUM, claude-haiku-5-5,  MEDIUM, claude-sonnet-5-5, HIGH",
            "REJECTION_CHECK, claude-haiku-5-5,  MEDIUM, claude-haiku-5-5,  MEDIUM, claude-sonnet-5-5, HIGH",
            "COMPANY_BRIEFS,  claude-haiku-5-5,  MEDIUM, claude-sonnet-5-5, HIGH,   claude-opus-5-5,   MEDIUM",
            "RATING,          claude-haiku-5-5,  MEDIUM, claude-sonnet-5-5, HIGH,   claude-opus-5-5,   MEDIUM",
            "TRANSLATION,     claude-haiku-5-5,  MEDIUM, claude-haiku-5-5,  MEDIUM, claude-sonnet-5-5, HIGH",
            "CV_REVIEW,       claude-sonnet-5-5, HIGH,   claude-opus-5-5,   MEDIUM, claude-opus-5-5,   MEDIUM",
            "CV_FIT,          claude-sonnet-5-5, HIGH,   claude-opus-5-5,   MEDIUM, claude-opus-5-5,   MEDIUM",
        })
        void resolve_everyModelOffered_givesFirstOfItsListAtItsDefaultEffort(
                AiTask task,
                String economy,
                Effort economyEffort,
                String balanced,
                Effort balancedEffort,
                String quality,
                Effort qualityEffort) {
            assertThat(Stream.of(ModelTier.values())
                            .map(tier ->
                                    resolve(task, AiSettings.preset(tier), offered(HAIKU, HAIKU_OLD, SONNET, OPUS))))
                    .containsExactly(
                            new TaskModel.Ready(task, anthropic(economy), economyEffort, null),
                            new TaskModel.Ready(task, anthropic(balanced), balancedEffort, null),
                            new TaskModel.Ready(task, anthropic(quality), qualityEffort, null));
        }

        @Test
        void resolve_firstNotOffered_givesNextAndNamesTheFirst() {
            assertThat(resolve(AiTask.RATING, BALANCED, offered(HAIKU, OPUS)))
                    .isEqualTo(new TaskModel.Ready(AiTask.RATING, anthropic(OPUS), Effort.MEDIUM, SONNET));
        }

        @Test
        void resolve_providerNotAsked_countsEveryModelAsOffered() {
            assertThat(resolve(AiTask.COMPANY_BRIEFS, BALANCED, ModelLists.NOT_ASKED))
                    .isEqualTo(new TaskModel.Ready(AiTask.COMPANY_BRIEFS, anthropic(SONNET), Effort.HIGH, null));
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
                    .isEqualTo(new TaskModel.Ready(task, anthropic(HAIKU_OLD), null, null));
        }

        @ParameterizedTest
        @EnumSource(names = {"COMPANY_BRIEFS", "RATING", "CV_REVIEW", "CV_FIT"})
        void resolve_taskOfTheLargeModel_givesItWithoutAPrice(AiTask task) {
            assertThat(resolve(task, BY_HAND, offered(HAIKU_OLD, NEW_SONNET)))
                    .isEqualTo(new TaskModel.Ready(task, anthropic(NEW_SONNET), null, null));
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
    class EachTaskOfItsOwn {

        private final AiSettings settings = AiSettingsFixture.differentPerTask().build();

        @ParameterizedTest
        @CsvSource({
            "CARD_CHECK,      claude-haiku-5-5,          MEDIUM",
            "HARD_RULES,      claude-haiku-5-5,          LOW",
            "REJECTION_CHECK, claude-haiku-5-5,          HIGH",
            "RATING,          claude-sonnet-5-5,         HIGH",
            "COMPANY_BRIEFS,  claude-sonnet-5-5,         LOW",
            "TRANSLATION,     claude-haiku-4-5-20251001,",
            "CV_REVIEW,       claude-opus-5-5,           XHIGH",
            "CV_FIT,          claude-opus-5-5,           MEDIUM",
        })
        void resolve_differentChoices_givesTheOneOfTheTask(AiTask task, String model, @Nullable Effort effort) {
            assertThat(resolve(task, settings, ModelLists.NOT_ASKED))
                    .isEqualTo(new TaskModel.Ready(task, anthropic(model), effort, null));
        }

        @ParameterizedTest
        @EnumSource(names = {"CARD_CHECK", "REJECTION_CHECK", "COMPANY_BRIEFS", "TRANSLATION", "CV_REVIEW", "CV_FIT"})
        void resolve_off_isOff(AiTask task) {
            assertThat(resolve(task, settings.with(task, new TaskChoice.Off()), ModelLists.NOT_ASKED))
                    .isEqualTo(new TaskModel.Off(task));
        }

        @ParameterizedTest
        @CsvSource({"HARD_RULES, hard_rules", "RATING, rating"})
        void resolve_nothingChosen_isBlocked(AiTask task, String name) {
            assertThat(resolve(task, AiSettings.EMPTY, ModelLists.NOT_ASKED))
                    .isEqualTo(new TaskModel.Blocked(
                            task, TaskProblem.NO_CHOICE, "No model is chosen for the task " + name));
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
                    .isEqualTo(new TaskModel.Ready(AiTask.RATING, anthropic(SONNET), Effort.HIGH, null));
        }
    }

    @Nested
    class Target {

        private static final ProviderAccess KEY = ProviderAccess.of(new ApiKey(ModelKeyFixture.KEY));

        @Test
        void target_modelThatThinksOnlyToRate_isForcedInEveryOtherCall() {
            assertThat(models.target(ready(HAIKU, Effort.LOW), KEY, CallCancel.NEVER))
                    .isEqualTo(new ModelTarget(
                            ProviderKind.ANTHROPIC, KEY, HAIKU, Effort.LOW, true, false, CallCancel.NEVER));
        }

        @Test
        void target_modelNeverForced_isNotForced() {
            assertThat(models.target(ready(SONNET, Effort.MAX), KEY, CallCancel.NEVER))
                    .isEqualTo(new ModelTarget(
                            ProviderKind.ANTHROPIC, KEY, SONNET, Effort.MAX, false, false, CallCancel.NEVER));
        }

        @Test
        void target_modelOutsideTheTable_isForcedInEveryCall() {
            assertThat(models.target(ready(NEW_SONNET, null), KEY, CallCancel.NEVER))
                    .isEqualTo(new ModelTarget(
                            ProviderKind.ANTHROPIC, KEY, NEW_SONNET, null, true, true, CallCancel.NEVER));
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

            assertThat(withoutTiers.tier(ModelTier.BALANCED, offered(HAIKU, SONNET)))
                    .isEqualTo(new TierChoice(ModelTier.BALANCED, null, null));
        }

        private TierChoice tier(ModelTier tier, ModelLists lists) {
            return models.tier(tier, lists);
        }
    }

    private TaskModel resolve(AiTask task, AiSettings settings, ModelLists lists) {
        return models.resolve(task, settings, lists);
    }

    private static TaskModel.Ready ready(String model, @Nullable Effort effort) {
        return new TaskModel.Ready(AiTask.RATING, anthropic(model), effort, null);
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
