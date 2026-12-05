package io.github.akolpako.jobscrawler.adapter.out.mongo;

import io.github.akolpako.jobscrawler.application.port.out.model.ModelKeyRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.domain.model.ModelKey;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

/**
 * Writes a key only by inserting a whole document. On DEBUG the template logs the body of an update and of a
 * replacement, which {@link MongoOperations#save} of a stored document is, but only the field names of an insert. A
 * new key therefore replaces the stored one by removing it with its version, then inserting the new one: another
 * instance may write in between, and then one of the two loses with a conflict.
 */
@Repository
class MongoModelKeyRepository implements ModelKeyRepository {

    private final MongoOperations mongo;

    MongoModelKeyRepository(MongoOperations mongo) {
        this.mongo = mongo;
    }

    @Override
    public Optional<ModelKey> find(ProviderKind provider) {
        return Optional.ofNullable(mongo.findById(ModelKeyDocument.idOf(provider), ModelKeyDocument.class))
                .map(ModelKeyDocument::toDomain);
    }

    @Override
    public ModelKey save(ModelKey key) {
        Long stored = key.version();
        if (stored != null) {
            removeStored(key.provider(), stored);
        }
        try {
            return mongo.insert(ModelKeyDocument.from(key, stored == null ? 0L : stored + 1))
                    .toDomain();
        } catch (DuplicateKeyException e) {
            throw new ConcurrentUpdateException(StoreRefusal.MODEL_KEY_STORED.with(), e);
        }
    }

    private void removeStored(ProviderKind provider, long version) {
        Query stored = Query.query(Criteria.where("_id")
                .is(ModelKeyDocument.idOf(provider))
                .and(Versioned.FIELD)
                .is(version));
        if (mongo.remove(stored, ModelKeyDocument.class).getDeletedCount() == 0) {
            throw new ConcurrentUpdateException(StoreRefusal.MODEL_KEY_CHANGED.with());
        }
    }

    @Override
    public void delete(ProviderKind provider) {
        mongo.remove(Query.query(Criteria.where("_id").is(ModelKeyDocument.idOf(provider))), ModelKeyDocument.class);
    }
}
