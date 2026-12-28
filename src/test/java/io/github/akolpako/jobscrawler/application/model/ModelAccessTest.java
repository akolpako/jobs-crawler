package io.github.akolpako.jobscrawler.application.model;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.akolpako.jobscrawler.application.fake.FakeModelCatalog;
import io.github.akolpako.jobscrawler.application.fake.FakeModelSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeModelTables;
import io.github.akolpako.jobscrawler.application.fake.FakeProviderAccessRepository;
import io.github.akolpako.jobscrawler.application.fake.MutableClock;
import io.github.akolpako.jobscrawler.domain.fixture.ModelKeyFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture;
import io.github.akolpako.jobscrawler.domain.model.AiSettings;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class ModelAccessTest {

    private final FakeModelSettingsRepository settings = new FakeModelSettingsRepository();
    private final FakeProviderAccessRepository keys = new FakeProviderAccessRepository();
    private final FakeModelTables tables =
            new FakeModelTables(ModelTableFixture.create().build());
    private final ModelAccess access = new ModelAccess(
            settings,
            keys,
            tables,
            new ProviderCheckService(
                    keys,
                    settings,
                    new FakeModelCatalog(),
                    new UnknownModelsLine(tables),
                    new MutableClock(Instant.parse("2026-12-06T10:00:00Z"))));

    @Test
    void current_noKeyAndNothingSaved_isThePresetsSoThatAKeyIsAskedFor() {
        assertThat(access.current()).isEqualTo(AiSettings.UNSAVED);
    }

    @Test
    void current_anthropicKeyAndNothingSaved_isThePresets() {
        keys.save(ModelKeyFixture.create().build());

        assertThat(access.current()).isEqualTo(AiSettings.UNSAVED);
    }

    @Test
    void current_openAiKeyAloneAndNothingSaved_hasNoModelChosen() {
        keys.save(ModelKeyFixture.create().withProvider(ProviderKind.OPENAI).build());

        assertThat(access.current()).isEqualTo(AiSettings.EMPTY);
    }

    @Test
    void current_bothKeysAndNothingSaved_isThePresets() {
        keys.save(ModelKeyFixture.create().build());
        keys.save(ModelKeyFixture.create().withProvider(ProviderKind.OPENAI).build());

        assertThat(access.current()).isEqualTo(AiSettings.UNSAVED);
    }

    @Test
    void current_planSaved_isThatPlan() {
        AiSettings saved = settings.save(AiSettings.EMPTY);

        assertThat(access.current()).isEqualTo(saved);
    }
}
