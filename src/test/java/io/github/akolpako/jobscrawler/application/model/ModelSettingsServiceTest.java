package io.github.akolpako.jobscrawler.application.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.fake.FakeModelSettingsRepository;
import io.github.akolpako.jobscrawler.application.fake.FakeModelTables;
import io.github.akolpako.jobscrawler.domain.fixture.ModelSettingsFixture;
import io.github.akolpako.jobscrawler.domain.fixture.ModelTableFixture;
import io.github.akolpako.jobscrawler.domain.model.ModelSettings;
import io.github.akolpako.jobscrawler.domain.model.PreferenceTables;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.Set;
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
}
