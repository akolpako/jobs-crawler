package io.github.akolpako.jobscrawler.application.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.assertj.core.api.InstanceOfAssertFactories.type;

import io.github.akolpako.jobscrawler.application.fake.FakeAgentActivity;
import io.github.akolpako.jobscrawler.application.fake.FakeEvaluationModel;
import io.github.akolpako.jobscrawler.application.fake.FakeModelCatalog;
import io.github.akolpako.jobscrawler.application.fake.FakeModelSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeModelTables;
import io.github.akolpako.jobscrawler.application.fake.FakeProviderAccessRepository;
import io.github.akolpako.jobscrawler.application.fake.ForwardingModelSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.ForwardingProviderAccessRepository;
import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.application.port.in.model.KeySummary;
import io.github.akolpako.jobscrawler.application.port.in.model.ModelOption;
import io.github.akolpako.jobscrawler.application.port.in.model.ProviderInUseException;
import io.github.akolpako.jobscrawler.application.port.in.model.ProviderOption;
import io.github.akolpako.jobscrawler.application.port.in.model.ProviderState;
import io.github.akolpako.jobscrawler.application.port.in.model.ProviderUnreachableException;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelSettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderAccessRepository;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderFailure;
import io.github.akolpako.jobscrawler.domain.fixture.AiSettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture;
import io.github.akolpako.jobscrawler.domain.fixture.OfferedModelFixture;
import io.github.akolpako.jobscrawler.domain.model.AiSettings;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.ApiKey;
import io.github.akolpako.jobscrawler.domain.model.KeyCheck;
import io.github.akolpako.jobscrawler.domain.model.KeyCheckOutcome;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.ProviderAccess;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.StageWorker;
import io.github.akolpako.jobscrawler.domain.model.TaskChoice;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class ProviderServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-05T10:00:00Z");
    private static final ProviderAccess NEW_ACCESS = ProviderAccess.of(new ApiKey("sk-test-1111111111111111WxYz"));

    private final FakeProviderAccessRepository keys = new FakeProviderAccessRepository();
    private final FakeModelSettingsRepository settings = new FakeModelSettingsRepository();
    private final FakeModelCatalog catalog = new FakeModelCatalog();
    private final ProviderService service = serviceOf(keys, settings);

    private ProviderService serviceOf(ProviderAccessRepository keysOf, ModelSettingsRepository settingsOf) {
        FakeModelTables tables = new FakeModelTables(ModelTableFixture.create().build());
        return new ProviderService(
                new ProviderCheckService(
                        keysOf, settingsOf, catalog, new UnknownModelsLine(tables), new MutableClock(NOW)),
                new ModelOptionsService(keysOf, tables, new FakeEvaluationModel(), new FakeAgentActivity()),
                settingsOf,
                keysOf);
    }

    @Nested
    class Save {

        @Test
        void accepted_answersWithTheModelsOfTheKey() {
            catalog.offers(List.of(OfferedModelFixture.of("claude-sonnet-5-5", "Claude Sonnet 5.5", "sonnet")
                    .build()));

            ProviderOption saved = service.save(ProviderKind.ANTHROPIC, NEW_ACCESS);

            assertThat(saved.state()).isEqualTo(ProviderState.ACCEPTED);
            assertThat(saved.key())
                    .isEqualTo(new KeySummary(
                            ProviderKind.ANTHROPIC, "WxYz", NOW, new KeyCheck(NOW, KeyCheckOutcome.ACCEPTED)));
            assertThat(saved.models()).extracting(ModelOption::id).containsExactly("claude-sonnet-5-5");
        }

        @Test
        void providerOutOfReach_storesTheKeyUnchecked() {
            catalog.failsWith(ProviderFailure.UNAVAILABLE);

            ProviderOption saved = service.save(ProviderKind.ANTHROPIC, NEW_ACCESS);

            assertThat(saved.state()).isEqualTo(ProviderState.UNCHECKED);
        }

        @Test
        void firstKey_storesAPlanWithoutAChoice() {
            service.save(ProviderKind.ANTHROPIC, NEW_ACCESS);

            assertThat(settings.find()).contains(AiSettings.EMPTY.withVersion(0L));
        }

        @Test
        void firstKeyRejected_storesNoPlan() {
            catalog.failsWith(ProviderFailure.KEY_REJECTED);

            catchThrowable(() -> service.save(ProviderKind.ANTHROPIC, NEW_ACCESS));

            assertThat(settings.find()).isEmpty();
        }

        @Test
        void replacedKeyAndNoPlanSaved_keepsTheOneTheServerWorkedWith() {
            keys.save(ModelKeyFixture.create().build());

            service.save(ProviderKind.ANTHROPIC, NEW_ACCESS);

            assertThat(settings.find())
                    .contains(AiSettings.preset(ModelTier.BALANCED).withVersion(0L));
        }

        @Test
        void planSaved_leavesIt() {
            AiSettings plan = settings.save(AiSettingsFixture.differentPerTask().build());

            service.save(ProviderKind.ANTHROPIC, NEW_ACCESS);

            assertThat(settings.find()).contains(plan);
        }

        @Test
        void rejected_keepsTheStoredKey() {
            keys.save(ModelKeyFixture.create().build());
            catalog.failsWith(ProviderFailure.KEY_REJECTED);

            assertThatThrownBy(() -> service.save(ProviderKind.ANTHROPIC, NEW_ACCESS))
                    .isInstanceOf(InvalidValueException.class);
            assertThat(keys.find(ProviderKind.ANTHROPIC))
                    .contains(ModelKeyFixture.create().withVersion(0L).build());
        }
    }

    @Nested
    class Check {

        @Test
        void stored_answersWithItsNewState() {
            keys.save(ModelKeyFixture.create().build());

            ProviderOption checked = service.check(ProviderKind.ANTHROPIC);

            assertThat(checked.state()).isEqualTo(ProviderState.ACCEPTED);
            assertThat(checked.modelsAsOf()).isEqualTo(NOW);
        }

        @Test
        void none_isRefused() {
            assertThatThrownBy(() -> service.check(ProviderKind.ANTHROPIC))
                    .isInstanceOf(InvalidValueException.class)
                    .hasMessage("Anthropic has no key: save one first");
        }

        @Test
        void providerOutOfReach_isRefusedAndKeepsTheKey() {
            keys.save(ModelKeyFixture.create().build());
            catalog.failsWith(ProviderFailure.UNAVAILABLE);

            assertThatThrownBy(() -> service.check(ProviderKind.ANTHROPIC))
                    .isInstanceOf(ProviderUnreachableException.class);
            assertThat(keys.find(ProviderKind.ANTHROPIC)).isPresent();
        }
    }

    @Nested
    class Delete {

        @BeforeEach
        void keyIsStored() {
            keys.save(ModelKeyFixture.create().build());
        }

        @Test
        void noPlanSaved_deletesTheKey() {
            service.delete(ProviderKind.ANTHROPIC, false);

            assertThat(keys.find(ProviderKind.ANTHROPIC)).isEmpty();
        }

        @Test
        void noTaskOnTheProvider_deletesTheKey() {
            settings.save(AiSettings.EMPTY);

            service.delete(ProviderKind.ANTHROPIC, false);

            assertThat(keys.find(ProviderKind.ANTHROPIC)).isEmpty();
        }

        @Test
        void tasksOnTheProvider_isRefusedWithThem() {
            settings.save(AiSettings.EMPTY
                    .with(AiTask.HARD_RULES, new TaskChoice.Preset(ModelTier.BALANCED))
                    .with(AiTask.CV_FIT, new TaskChoice.Preset(ModelTier.QUALITY)));

            Throwable refusal = catchThrowable(() -> service.delete(ProviderKind.ANTHROPIC, false));

            assertThat(refusal)
                    .asInstanceOf(type(ProviderInUseException.class))
                    .extracting(ProviderInUseException::tasks)
                    .isEqualTo(List.of(AiTask.HARD_RULES, AiTask.CV_FIT));
        }

        @Test
        void tasksOnTheProvider_changesNothing() {
            AiSettings plan = settings.save(AiSettingsFixture.differentPerTask().build());

            catchThrowable(() -> service.delete(ProviderKind.ANTHROPIC, false));

            assertThat(settings.find()).contains(plan);
            assertThat(keys.find(ProviderKind.ANTHROPIC)).isPresent();
        }

        @Test
        void stagesLeftToTheAgent_countTheirTasksToo() {
            settings.save(AiSettingsFixture.create()
                    .withWorkers(StageWorker.AGENT, StageWorker.AGENT)
                    .build());

            assertThatThrownBy(() -> service.delete(ProviderKind.ANTHROPIC, false))
                    .isInstanceOf(ProviderInUseException.class);
        }

        @Test
        void release_deletesTheKeyAndFreesEveryTask() {
            settings.save(AiSettingsFixture.differentPerTask().build());

            service.delete(ProviderKind.ANTHROPIC, true);

            assertThat(keys.find(ProviderKind.ANTHROPIC)).isEmpty();
            assertThat(settings.find())
                    .contains(AiSettingsFixture.differentPerTask()
                            .build()
                            .without(ProviderKind.ANTHROPIC)
                            .withVersion(1L));
        }

        @Test
        void release_noPlanSaved_savesNone() {
            service.delete(ProviderKind.ANTHROPIC, true);

            assertThat(settings.find()).isEmpty();
        }

        @Test
        void release_serverDiesBeforeTheKeyIsDeleted_leavesNoTaskOnTheProvider() {
            settings.save(AiSettingsFixture.differentPerTask().build());
            ProviderService dying = serviceOf(new DiesBeforeDelete(keys), settings);

            catchThrowable(() -> dying.delete(ProviderKind.ANTHROPIC, true));

            assertThat(settings.find().orElseThrow().tasksOf(ProviderKind.ANTHROPIC))
                    .isEmpty();
            assertThat(keys.find(ProviderKind.ANTHROPIC)).isPresent();
        }

        @Test
        void release_planSavedMeanwhile_freesTheTasksOfTheNewPlan() {
            settings.save(AiSettingsFixture.differentPerTask().build());
            ProviderService late = serviceOf(keys, new AnotherTabSavesFirst(settings));

            late.delete(ProviderKind.ANTHROPIC, true);

            AiSettings left = settings.find().orElseThrow();
            assertThat(left.tasksOf(ProviderKind.ANTHROPIC)).isEmpty();
            assertThat(left.evaluate()).isEqualTo(StageWorker.AGENT);
        }
    }

    private static final class DiesBeforeDelete extends ForwardingProviderAccessRepository {

        DiesBeforeDelete(ProviderAccessRepository delegate) {
            super(delegate);
        }

        @Override
        public void delete(ProviderKind provider) {
            throw new IllegalStateException("killed");
        }
    }

    private static final class AnotherTabSavesFirst extends ForwardingModelSettingsRepository {

        private boolean saved;

        AnotherTabSavesFirst(ModelSettingsRepository delegate) {
            super(delegate);
        }

        @Override
        public AiSettings save(AiSettings changed) {
            if (!saved) {
                saved = true;
                super.save(AiSettingsFixture.create()
                        .withWorkers(StageWorker.AGENT, StageWorker.API)
                        .withVersion(find().orElseThrow().version())
                        .build());
            }
            return super.save(changed);
        }
    }
}
