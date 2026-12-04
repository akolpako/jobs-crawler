package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.config.SettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.domain.config.Settings;
import java.util.Objects;
import java.util.Optional;

public final class FakeSettingsRepository implements SettingsRepository {

    private Settings settings;

    @Override
    public synchronized Optional<Settings> find() {
        return Optional.ofNullable(settings);
    }

    @Override
    public synchronized Settings save(Settings changed) {
        Long stored = settings == null ? null : settings.version();
        if (!Objects.equals(stored, changed.version())) {
            throw new ConcurrentUpdateException(
                    stored == null ? StoreRefusal.SETTINGS_CHANGED.with() : StoreRefusal.SETTINGS_STORED.with());
        }
        settings = changed.withVersion(stored == null ? 0L : stored + 1);
        return settings;
    }

    /** Stores {@code changed} over whatever is stored, as a test setup step. */
    public Settings replace(Settings changed) {
        return save(changed.withVersion(find().map(Settings::version).orElse(null)));
    }
}
