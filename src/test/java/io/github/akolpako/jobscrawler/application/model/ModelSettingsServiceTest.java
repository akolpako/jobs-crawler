package io.github.akolpako.jobscrawler.application.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.fake.FakeModelSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeModelTables;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.fixture.AiSettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelSettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture;
import io.github.akolpako.jobscrawler.domain.model.AiSettings;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.ModelSettings;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.PreferenceTables;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.StageWorker;
import io.github.akolpako.jobscrawler.domain.model.TaskChoice;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.Set;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class ModelSettingsServiceTest {

    private final FakeModelSettingsRepository repository = new FakeModelSettingsRepository();
    private final ModelSettingsService service = new ModelSettingsService(
            repository,
            new PreferenceTables(Set.of(ProviderKind.ANTHROPIC)),
            new FakeModelTables(ModelTableFixture.create().build()));

    @Test
    void settings_nothingSaved_areAutoBalancedDefaults() {
        assertThat(service.settings()).isEqualTo(ModelSettings.DEFAULT);
    }

    @Test
    void saveSettings_new_areReadBackWithVersion() {
        ModelSettings settings = ModelSettingsFixture.create().build();

        service.saveSettings(settings);

        assertThat(service.settings()).isEqualTo(settings.withVersion(0L));
    }

    @Test
    void saveSettings_autoWithoutTable_storesNothing() {
        ModelSettingsService withoutTables = new ModelSettingsService(
                repository,
                new PreferenceTables(Set.of()),
                new FakeModelTables(ModelTableFixture.create().build()));

        assertThatThrownBy(() ->
                        withoutTables.saveSettings(ModelSettingsFixture.create().build()))
                .isInstanceOf(InvalidValueException.class);
        assertThat(repository.find()).isEmpty();
    }

    @Nested
    class PlanTheClientHasNoWordsFor {

        private final AiSettings plan = repository.save(AiSettingsFixture.differentPerTask()
                .withWorkers(StageWorker.AGENT, StageWorker.AGENT)
                .build());

        @Test
        void settings_showTheModelsOfTheHardRulesAndTheRating() {
            assertThat(service.settings())
                    .isEqualTo(ModelSettingsFixture.create()
                            .withModels("claude-haiku-5-5", "claude-sonnet-5-5")
                            .withBriefs(true)
                            .withVersion(0L)
                            .build());
        }

        @Test
        void saveSettings_modelsAsShown_keepsTheChoiceOfEveryTask() {
            service.saveSettings(shownWith().withLimits(7, "1").build());

            assertThat(repository.find())
                    .contains(AiSettingsFixture.differentPerTask()
                            .withWorkers(StageWorker.AGENT, StageWorker.AGENT)
                            .withLimits(7, "1")
                            .withVersion(1L)
                            .build());
        }

        @Test
        void saveSettings_briefsOff_switchesOnlyThemOff() {
            service.saveSettings(shownWith().withBriefs(false).build());

            assertThat(repository.find())
                    .contains(plan.with(AiTask.COMPANY_BRIEFS, new TaskChoice.Off())
                            .withVersion(1L));
        }

        @Test
        void saveSettings_anotherTier_putsEveryTaskOnIt() {
            service.saveSettings(shownWith().withTier(ModelTier.ECONOMY).build());

            assertThat(repository.find())
                    .contains(AiSettingsFixture.create()
                            .withTier(ModelTier.ECONOMY)
                            .withBriefs(true)
                            .withWorkers(StageWorker.AGENT, StageWorker.AGENT)
                            .withVersion(1L)
                            .build());
        }

        @Test
        void saveSettings_otherModels_putsEveryTaskOnOneOfThem() {
            service.saveSettings(shownWith()
                    .withModels("claude-haiku-5-5", "claude-opus-5-5")
                    .build());

            assertThat(repository.find())
                    .contains(AiSettingsFixture.create()
                            .withModels("claude-haiku-5-5", "claude-opus-5-5")
                            .withBriefs(true)
                            .withWorkers(StageWorker.AGENT, StageWorker.AGENT)
                            .withVersion(1L)
                            .build());
        }

        private ModelSettingsFixture shownWith() {
            return ModelSettingsFixture.create()
                    .withModels("claude-haiku-5-5", "claude-sonnet-5-5")
                    .withBriefs(true)
                    .withVersion(0L);
        }
    }

    @Nested
    class TasksTheClientHasNoSwitchFor {

        @Test
        void saveSettings_anotherTier_leavesThemOff() {
            repository.save(AiSettingsFixture.create()
                    .withOff(AiTask.CARD_CHECK)
                    .withOff(AiTask.REJECTION_CHECK)
                    .withOff(AiTask.CV_FIT)
                    .build());

            service.saveSettings(ModelSettingsFixture.create()
                    .withTier(ModelTier.ECONOMY)
                    .withVersion(0L)
                    .build());

            assertThat(repository.find())
                    .contains(AiSettingsFixture.create()
                            .withTier(ModelTier.ECONOMY)
                            .withOff(AiTask.CARD_CHECK)
                            .withOff(AiTask.REJECTION_CHECK)
                            .withOff(AiTask.CV_FIT)
                            .withVersion(1L)
                            .build());
        }

        @Test
        void saveSettings_adviceSwitchedOn_switchesBothOn() {
            repository.save(AiSettingsFixture.create().withCvAdvice(false).build());

            service.saveSettings(ModelSettingsFixture.create().withVersion(0L).build());

            assertThat(repository.find())
                    .contains(AiSettingsFixture.create().withVersion(1L).build());
        }
    }

    @Nested
    class Versions {

        @Test
        void saveSettings_readBeforeTheKeyKeptThePlan_isNotLate() {
            repository.save(AiSettings.UNSAVED);

            service.saveSettings(ModelSettingsFixture.create().build());

            assertThat(repository.find())
                    .contains(AiSettingsFixture.create().withVersion(1L).build());
        }

        @Test
        void saveSettings_readBeforeAnotherPlanWasSaved_isAConflict() {
            repository.save(AiSettingsFixture.differentPerTask().build());
            ModelSettings late = ModelSettingsFixture.create().build();

            assertThatThrownBy(() -> service.saveSettings(late)).isInstanceOf(ConcurrentUpdateException.class);
        }

        @Test
        void saveSettings_staleVersion_isAConflict() {
            repository.save(repository.save(AiSettings.UNSAVED));
            ModelSettings late = ModelSettingsFixture.create().withVersion(0L).build();

            assertThatThrownBy(() -> service.saveSettings(late)).isInstanceOf(ConcurrentUpdateException.class);
        }
    }
}
