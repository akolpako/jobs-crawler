package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import io.github.akolpako.jobscrawler.adapter.out.mongo.ModelSettingsDocument;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelSettingsRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.domain.model.ModelSettings;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.stereotype.Repository;

@Repository
public class MongoModelSettingsRepository implements ModelSettingsRepository {

    private final MongoOperations mongo;

    public MongoModelSettingsRepository(MongoOperations mongo) {
        this.mongo = mongo;
    }

    @Override
    public Optional<ModelSettings> find() {
        return Optional.ofNullable(mongo.findById(ModelSettingsDocument.ID, ModelSettingsDocument.class))
                .map(ModelSettingsDocument::toDomain);
    }

    @Override
    public ModelSettings save(ModelSettings settings) {
        try {
            return Versioned.replace(
                            mongo, ModelSettingsDocument.from(settings), StoreRefusal.MODEL_SETTINGS_CHANGED.with())
                    .toDomain();
        } catch (DuplicateKeyException e) {
            throw new ConcurrentUpdateException(StoreRefusal.MODEL_SETTINGS_STORED.with(), e);
        }
    }
}
