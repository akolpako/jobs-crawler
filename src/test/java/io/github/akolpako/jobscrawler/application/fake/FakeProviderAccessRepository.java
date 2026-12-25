package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.model.ProviderAccessRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.domain.model.ModelKey;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.UnreadableKey;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public final class FakeProviderAccessRepository implements ProviderAccessRepository {

    private final Map<ProviderKind, ModelKey> keys = new EnumMap<>(ProviderKind.class);

    @Override
    public synchronized Optional<ModelKey> find(ProviderKind provider) {
        return Optional.ofNullable(keys.get(provider));
    }

    @Override
    public Optional<UnreadableKey> findUnreadable(ProviderKind provider) {
        return Optional.empty();
    }

    @Override
    public synchronized ModelKey save(ModelKey key) {
        ModelKey current = keys.get(key.provider());
        Long stored = current == null ? null : current.version();
        if (!Objects.equals(stored, key.version())) {
            throw new ConcurrentUpdateException(
                    stored == null ? StoreRefusal.MODEL_KEY_CHANGED.with() : StoreRefusal.MODEL_KEY_STORED.with());
        }
        ModelKey saved = key.withVersion(stored == null ? 0L : stored + 1);
        keys.put(key.provider(), saved);
        return saved;
    }

    @Override
    public synchronized void delete(ProviderKind provider) {
        keys.remove(provider);
    }
}
