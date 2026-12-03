package io.github.akolpako.jobscrawler.application.port.out.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.domain.config.Settings;
import io.github.akolpako.jobscrawler.domain.config.TitleRules;
import io.github.akolpako.jobscrawler.domain.fixture.SettingsFixture;
import java.util.List;
import org.junit.jupiter.api.Test;

public abstract class SettingsRepositoryContract {

    private static final Settings SETTINGS = SettingsFixture.create()
            .withTitleRules(
                    new TitleRules(List.of("java", "entwickler"), List.of("junior", "praktik*"), List.of("java")))
            .withCompanySuffixes("AG", "S.A.", "(Schweiz)")
            .withReevaluateDays(30)
            .build();

    protected abstract SettingsRepository repository();

    @Test
    void find_nothingSaved_isEmpty() {
        assertThat(repository().find()).isEmpty();
    }

    @Test
    void save_settings_areFound() {
        Settings saved = repository().save(SETTINGS);

        assertThat(repository().find()).contains(saved);
        assertThat(saved).isEqualTo(SETTINGS.withVersion(0L));
    }

    @Test
    void save_twice_findsLatest() {
        Settings saved = repository().save(SETTINGS);
        Settings changed = SettingsFixture.create()
                .withTitleRules(TitleRules.empty())
                .withReevaluateDays(90)
                .build();

        repository().save(changed.withVersion(saved.version()));

        assertThat(repository().find()).contains(changed.withVersion(1L));
    }

    @Test
    void save_newWhileStored_throwsConcurrentUpdate() {
        repository().save(SETTINGS);

        assertThatThrownBy(() -> repository().save(SETTINGS)).isInstanceOf(ConcurrentUpdateException.class);
    }

    @Test
    void save_staleVersion_throwsConcurrentUpdate() {
        Settings saved = repository().save(SETTINGS);
        repository().save(saved);

        assertThatThrownBy(() -> repository().save(saved)).isInstanceOf(ConcurrentUpdateException.class);
    }
}
