package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

import io.github.akolpako.jobscrawler.adapter.out.mongo.SourceConfigDocument;
import io.github.akolpako.jobscrawler.application.port.out.collect.SourceNames;
import io.github.akolpako.jobscrawler.application.port.out.config.SourceConfigRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import io.github.akolpako.jobscrawler.domain.shared.Message;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

@Repository
public class MongoSourceConfigRepository implements SourceConfigRepository {

    private final MongoOperations mongo;

    private final SourceNames names;

    public MongoSourceConfigRepository(MongoOperations mongo, SourceNames names) {
        this.mongo = mongo;
        this.names = names;
    }

    @Override
    public List<SourceConfig> findAll() {
        return mongo.find(new Query().with(Sort.by("_id")), SourceConfigDocument.class).stream()
                .map(SourceConfigDocument::toDomain)
                .toList();
    }

    @Override
    public Optional<SourceConfig> findById(String id) {
        return Optional.ofNullable(mongo.findById(id, SourceConfigDocument.class))
                .map(SourceConfigDocument::toDomain);
    }

    @Override
    public SourceConfig save(SourceConfig config) {
        try {
            return Versioned.replace(mongo, SourceConfigDocument.from(config), changed(config.id()))
                    .toDomain();
        } catch (DuplicateKeyException e) {
            throw new ConcurrentUpdateException(StoreRefusal.SOURCE_STORED.with(names.name(config.id())), e);
        }
    }

    @Override
    public void delete(SourceConfig config) {
        String id = config.id();
        long version = Versioned.require(config.version(), "Source config " + id);
        long removed = mongo.remove(
                        query(where("_id").is(id).and(Versioned.FIELD).is(version)), SourceConfigDocument.class)
                .getDeletedCount();
        if (removed == 0 && mongo.exists(query(where("_id").is(id)), SourceConfigDocument.class)) {
            throw new ConcurrentUpdateException(changed(id));
        }
    }

    private Message changed(String id) {
        return StoreRefusal.SOURCE_CHANGED.with(names.name(id));
    }
}
