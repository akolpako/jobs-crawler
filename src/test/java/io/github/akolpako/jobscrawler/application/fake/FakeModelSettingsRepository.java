package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.model.ModelSettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.domain.model.AiSettings;
import java.util.Objects;
import java.util.Optional;

public final class FakeModelSettingsRepository implements ModelSettingsRepository {

    private AiSettings settings;

    @Override
    public synchronized Optional<AiSettings> find() {
        return Optional.ofNullable(settings);
    }

    @Override
    public synchronized AiSettings save(AiSettings changed) {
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
