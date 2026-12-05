package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.model.ModelSettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.domain.model.ModelSettings;
import java.util.Objects;
import java.util.Optional;

public final class FakeModelSettingsRepository implements ModelSettingsRepository {

    private ModelSettings settings;

    @Override
    public synchronized Optional<ModelSettings> find() {
        return Optional.ofNullable(settings);
    }

    @Override
    public synchronized ModelSettings save(ModelSettings changed) {
        Long stored = settings == null ? null : settings.version();
        if (!Objects.equals(stored, changed.version())) {
            throw new ConcurrentUpdateException(
                    stored == null
                            ? StoreRefusal.MODEL_SETTINGS_CHANGED.with()
                            : StoreRefusal.MODEL_SETTINGS_STORED.with());
        }
        settings = changed.withVersion(stored == null ? 0L : stored + 1);
        return settings;
    }
}
