package io.github.akolpako.jobscrawler.application.model;

import static io.github.akolpako.jobscrawler.domain.fixture.ModelRefFixture.anthropic;
import static io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture.HAIKU;
import static io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture.HAIKU_OLD;
import static io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture.OPUS;
import static io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture.SONNET;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel;
import io.github.akolpako.jobscrawler.application.fake.FakeModelSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeModelTables;
import io.github.akolpako.jobscrawler.application.fake.FakeProviderAccessRepository;
import io.github.akolpako.jobscrawler.application.fake.ForwardingProviderAccessRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.fixture.AiSettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture;
import io.github.akolpako.jobscrawler.domain.fixture.OfferedModelFixture;
import io.github.akolpako.jobscrawler.domain.model.AiSettings;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.Effort;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.TaskChoice;
import io.github.akolpako.jobscrawler.domain.model.UnreadableKey;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.time.Instant;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

class ModelPlanServiceTest {

    private static final Instant CHECKED = Instant.parse("2026-12-05T10:00:00Z");
    private static final String NOT_IN_TABLE = "claude-sonnet-5-9";
    private static final String GONE = "claude-opus-4-1";

    private final FakeModelSettingsRepository settings = new FakeModelSettingsRepository();
    private final FakeProviderAccessRepository keys = new FakeProviderAccessRepository();
    private final ModelPlanService service = new ModelPlanService(
            settings, keys, new FakeModelTables(ModelTableFixture.create().build()), new FakeEvaluationModel());

    @Test
    void plan_nothingSaved_hasNoChoice() {
        assertThat(service.plan()).isEqualTo(AiSettings.EMPTY);
    }

    @Test
    void plan_keyAndNothingSaved_isTheOneTheServerWorksWith() {
        keys.save(ModelKeyFixture.create().build());

        assertThat(service.plan()).isEqualTo(AiSettings.preset(ModelTier.BALANCED));
    }

    @Test
    void plan_unreadableKeyAndNothingSaved_isTheOneTheServerWorkedWith() {
        ModelPlanService afterALostMasterKey = new ModelPlanService(
                settings,
                new KeyOfALostMasterKey(keys),
                new FakeModelTables(ModelTableFixture.create().build()),
                new FakeEvaluationModel());

        assertThat(afterALostMasterKey.plan()).isEqualTo(AiSettings.preset(ModelTier.BALANCED));
    }

    @Nested
    class KeyWithItsModels {

        @BeforeEach
        void acceptedKey() {
            keys.save(ModelKeyFixture.create()
                    .withOffered(
                            CHECKED,
                            OfferedModelFixture.of(HAIKU, "Claude Haiku 5.5", "haiku"),
                            OfferedModelFixture.of(HAIKU_OLD, "Claude Haiku 4.5", "haiku"),
                            OfferedModelFixture.of(SONNET, "Claude Sonnet 5.5", "sonnet"),
                            OfferedModelFixture.of(OPUS, "Claude Opus 5.5", "opus")
                                    .withWebSearch(false),
                            OfferedModelFixture.of(NOT_IN_TABLE, "Claude Sonnet 5.9", "sonnet")
                                    .withEfforts(Effort.LOW, Effort.HIGH))
                    .build());
        }

        @Test
        void savePlan_anotherChoiceForEachTask_isReadBack() {
            AiSettings plan = AiSettingsFixture.differentPerTask().build();

            AiSettings saved = service.savePlan(plan);

            assertThat(saved).isEqualTo(plan.withVersion(0L));
            assertThat(service.plan()).isEqualTo(saved);
        }

        @Test
        void savePlan_oneTaskOfAPreset_leavesTheOthersOnThePreset() {
            AiSettings stored = service.savePlan(
                    AiSettingsFixture.create().withTier(ModelTier.BALANCED).build());

            service.savePlan(stored.with(AiTask.RATING, new TaskChoice.Fixed(anthropic(HAIKU), Effort.HIGH)));

            assertThat(service.plan())
                    .isEqualTo(AiSettingsFixture.create()
                            .withTier(ModelTier.BALANCED)
                            .withModel(AiTask.RATING, HAIKU, Effort.HIGH)
                            .withVersion(1L)
                            .build());
        }

        @ParameterizedTest
        @CsvSource({
            HAIKU + ", MEDIUM",
            SONNET + ", HIGH",
            HAIKU_OLD + ",",
            NOT_IN_TABLE + ",",
        })
        void savePlan_modelWithoutEffort_getsTheDefaultOfTheModel(String model, @Nullable Effort expected) {
            AiSettings saved = service.savePlan(AiSettingsFixture.create()
                    .withModel(AiTask.RATING, model, null)
                    .build());

            assertThat(saved.choice(AiTask.RATING)).isEqualTo(new TaskChoice.Fixed(anthropic(model), expected));
        }

        @ParameterizedTest
        @CsvSource(textBlock = """
                HARD_RULES,     claude-opus-4-1,           LOW,    Evaluation: hard rules: model claude-opus-4-1 is not in the list of models Anthropic gives your key
                COMPANY_BRIEFS, claude-opus-5-5,           LOW,    Evaluation: briefs of companies: model claude-opus-5-5 of Anthropic cannot search the web
                TRANSLATION,    claude-haiku-4-5-20251001, LOW,    Evaluation: translation: model claude-haiku-4-5-20251001 does not take effort low
                CV_FIT,         claude-sonnet-5-9,         MEDIUM, CV: recommendations for a vacancy: model claude-sonnet-5-9 does not take effort medium
                """)
        void savePlan_choiceThatCannotWork_isRefusedWithTheTask(
                AiTask task, String model, Effort effort, String message) {
            AiSettings plan =
                    AiSettingsFixture.create().withModel(task, model, effort).build();

            assertThatThrownBy(() -> service.savePlan(plan))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage(message);
            assertThat(settings.find()).isEmpty();
        }

        @Test
        void savePlan_effortTheProviderNamesForAModelOutsideTheTable_isSaved() {
            AiSettings saved = service.savePlan(AiSettingsFixture.create()
                    .withModel(AiTask.RATING, NOT_IN_TABLE, Effort.HIGH)
                    .build());

            assertThat(saved.choice(AiTask.RATING))
                    .isEqualTo(new TaskChoice.Fixed(anthropic(NOT_IN_TABLE), Effort.HIGH));
        }

        @Test
        void savePlan_modelGoneButNotTouched_letsAnotherTaskChange() {
            AiSettings stored = settings.save(AiSettingsFixture.create()
                    .withModel(AiTask.HARD_RULES, GONE, null)
                    .build());

            AiSettings saved = service.savePlan(stored.with(AiTask.TRANSLATION, new TaskChoice.Off()));

            assertThat(saved.isOff(AiTask.TRANSLATION)).isTrue();
        }

        @Test
        void savePlan_staleVersion_isAConflict() {
            AiSettings read =
                    service.savePlan(AiSettingsFixture.differentPerTask().build());
            service.savePlan(read);

            assertThatThrownBy(() -> service.savePlan(read)).isInstanceOf(ConcurrentUpdateException.class);
        }
    }

    @Nested
    class KeyNeverAccepted {

        @Test
        void savePlan_modelNobodyListed_isSaved() {
            keys.save(ModelKeyFixture.create().build());
            AiSettings plan = AiSettingsFixture.create()
                    .withModel(AiTask.RATING, OPUS, Effort.LOW)
                    .build();

            AiSettings saved = service.savePlan(plan);

            assertThat(saved).isEqualTo(plan.withVersion(0L));
        }
    }

    @Nested
    class NoKey {

        @Test
        void savePlan_nothingButSwitchesAndLimits_isSaved() {
            AiSettings plan = AiSettings.EMPTY.withLimits(
                    AiSettingsFixture.create().withLimits(7, "1").build().limits());

            AiSettings saved = service.savePlan(plan);

            assertThat(saved).isEqualTo(plan.withVersion(0L));
        }

        @ParameterizedTest
        @EnumSource(ModelTier.class)
        void savePlan_preset_isRefusedWithTheTask(ModelTier tier) {
            AiSettings plan = AiSettings.EMPTY.with(AiTask.RATING, new TaskChoice.Preset(tier));

            assertThatThrownBy(() -> service.savePlan(plan))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("Evaluation: rating: provider Anthropic is not set up: save its key first");
        }

        @Test
        void savePlan_modelByHand_isRefusedWithTheTask() {
            AiSettings plan =
                    AiSettings.EMPTY.with(AiTask.CARD_CHECK, new TaskChoice.Fixed(anthropic(HAIKU), Effort.LOW));

            assertThatThrownBy(() -> service.savePlan(plan))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("Collection: check of the cards: provider Anthropic is not set up: save its key first");
        }
    }

    private static final class KeyOfALostMasterKey extends ForwardingProviderAccessRepository {

        KeyOfALostMasterKey(FakeProviderAccessRepository delegate) {
            super(delegate);
        }

        @Override
        public Optional<UnreadableKey> findUnreadable(ProviderKind provider) {
            return Optional.of(new UnreadableKey(provider, "AbCd", ModelKeyFixture.SAVED_AT));
        }
    }
}
