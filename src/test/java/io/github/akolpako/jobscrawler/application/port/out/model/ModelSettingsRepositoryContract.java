package io.github.akolpako.jobscrawler.application.port.out.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.fixture.AiSettingsFixture;
import io.github.akolpako.jobscrawler.domain.model.AiSettings;
import io.github.akolpako.jobscrawler.domain.model.StageWorker;
import org.junit.jupiter.api.Test;

public abstract class ModelSettingsRepositoryContract {

    private static final AiSettings MANUAL = AiSettingsFixture.create()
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
        AiSettings saved = repository().save(MANUAL);

        assertThat(repository().find()).contains(saved);
        assertThat(saved).isEqualTo(MANUAL.withVersion(0L));
    }

    @Test
    void save_overStored_findsLatest() {
        AiSettings saved = repository().save(MANUAL);
        AiSettings auto = AiSettingsFixture.create().withBriefs(true).build();

        repository().save(auto.withVersion(saved.version()));

        assertThat(repository().find()).contains(auto.withVersion(1L));
    }

    @Test
    void save_differentChoicePerTask_findsEachAsSaved() {
        AiSettings different = AiSettingsFixture.differentPerTask()
                .withWorkers(StageWorker.AGENT, StageWorker.API)
                .build();

        repository().save(different);

        assertThat(repository().find()).contains(different.withVersion(0L));
    }

    @Test
    void save_nothingChosenForRequiredTasks_isFoundAsSaved() {
        repository().save(AiSettings.EMPTY);

        assertThat(repository().find()).contains(AiSettings.EMPTY.withVersion(0L));
    }

    @Test
    void save_newWhileStored_throwsConcurrentUpdate() {
        repository().save(MANUAL);

        assertThatThrownBy(() -> repository().save(MANUAL)).isInstanceOf(ConcurrentUpdateException.class);
    }

    @Test
    void save_staleVersion_throwsConcurrentUpdate() {
        AiSettings saved = repository().save(MANUAL);
        repository().save(saved);

        assertThatThrownBy(() -> repository().save(saved)).isInstanceOf(ConcurrentUpdateException.class);
    }
}
