package io.github.akolpako.jobscrawler.application.port.out.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.fixture.ModelSettingsFixture;
import io.github.akolpako.jobscrawler.domain.model.ModelSettings;
import org.junit.jupiter.api.Test;

public abstract class ModelSettingsRepositoryContract {

    private static final ModelSettings MANUAL = ModelSettingsFixture.create()
            .withModels("claude-haiku-5-5", "claude-opus-5-5")
            .withLimits(1000, "1000")
            .build();

    protected abstract ModelSettingsRepository repository();

    @Test
    void find_nothingSaved_isEmpty() {
        assertThat(repository().find()).isEmpty();
    }

    @Test
    void save_new_isFoundWithFirstVersion() {
        ModelSettings saved = repository().save(MANUAL);

        assertThat(repository().find()).contains(saved);
        assertThat(saved).isEqualTo(MANUAL.withVersion(0L));
    }

    @Test
    void save_overStored_findsLatest() {
        ModelSettings saved = repository().save(MANUAL);
        ModelSettings auto = ModelSettingsFixture.create().withBriefs(true).build();

        repository().save(auto.withVersion(saved.version()));

        assertThat(repository().find()).contains(auto.withVersion(1L));
    }

    @Test
    void save_newWhileStored_throwsConcurrentUpdate() {
        repository().save(MANUAL);

        assertThatThrownBy(() -> repository().save(MANUAL)).isInstanceOf(ConcurrentUpdateException.class);
    }

    @Test
    void save_staleVersion_throwsConcurrentUpdate() {
        ModelSettings saved = repository().save(MANUAL);
        repository().save(saved);

        assertThatThrownBy(() -> repository().save(saved)).isInstanceOf(ConcurrentUpdateException.class);
    }
}
