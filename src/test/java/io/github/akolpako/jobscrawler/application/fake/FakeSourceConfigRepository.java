package io.github.akolpako.jobscrawler.application.fake;

import io.github.akolpako.jobscrawler.application.port.out.config.SourceConfigRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;

public final class FakeSourceConfigRepository implements SourceConfigRepository {

    private final TreeMap<String, SourceConfig> configs = new TreeMap<>();

    @Override
    public synchronized List<SourceConfig> findAll() {
        return List.copyOf(configs.values());
    }

    @Override
    public synchronized Optional<SourceConfig> findById(String id) {
        return Optional.ofNullable(configs.get(id));
    }

    @Override
    public synchronized SourceConfig save(SourceConfig config) {
        SourceConfig current = configs.get(config.id());
        Long stored = current == null ? null : current.version();
        if (!Objects.equals(stored, config.version())) {
            throw new ConcurrentUpdateException(StoreRefusal.SOURCE_CHANGED.with(config.id()));
        }
        SourceConfig saved = config.withVersion(stored == null ? 0L : stored + 1);
        configs.put(config.id(), saved);
        return saved;
    }

    @Override
    public synchronized void delete(SourceConfig config) {
        if (config.version() == null) {
            throw new IllegalArgumentException("Source config " + config.id() + " is not stored yet");
        }
        SourceConfig current = configs.get(config.id());
        if (current == null) {
            return;
        }
        if (!Objects.equals(current.version(), config.version())) {
            throw new ConcurrentUpdateException(StoreRefusal.SOURCE_CHANGED.with(config.id()));
        }
        configs.remove(config.id());
    }

    /** Stores {@code config} over whatever is stored with its id, as a test setup step. */
    public SourceConfig replace(SourceConfig config) {
        return save(config.withVersion(
                findById(config.id()).map(SourceConfig::version).orElse(null)));
    }
}
