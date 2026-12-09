package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import io.github.akolpako.jobscrawler.adapter.out.mongo.SettingsDocument;
import io.github.akolpako.jobscrawler.application.port.out.config.SettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.domain.config.Settings;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.stereotype.Repository;

@Repository
public class MongoSettingsRepository implements SettingsRepository {

    private final MongoOperations mongo;

    public MongoSettingsRepository(MongoOperations mongo) {
        this.mongo = mongo;
    }

    @Override
    public Optional<Settings> find() {
        return Optional.ofNullable(mongo.findById(SettingsDocument.ID, SettingsDocument.class))
                .map(SettingsDocument::toDomain);
    }

    @Override
    public Settings save(Settings settings) {
        try {
            return Versioned.replace(mongo, SettingsDocument.from(settings), StoreRefusal.SETTINGS_CHANGED.with())
                    .toDomain();
        } catch (DuplicateKeyException e) {
            throw new ConcurrentUpdateException(StoreRefusal.SETTINGS_STORED.with(), e);
        }
    }
}
