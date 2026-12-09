package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import com.mongodb.client.model.Filters;
import io.github.akolpako.jobscrawler.adapter.out.mongo.ModelKeyDocument;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelKeyRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.domain.model.ModelKey;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.util.Optional;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

/**
 * On DEBUG the template logs the body of an update and of a replacement, which {@link MongoOperations#save} of a stored
 * document is, but only the field names of an insert. A new key is therefore inserted through the template, and a
 * stored one is replaced in one step on the driver's collection, which the template does not log, guarded by its
 * version. A reader on any instance finds either the old document or the new one, never none.
 */
@Repository
public class MongoModelKeyRepository implements ModelKeyRepository {

    private final MongoOperations mongo;

    public MongoModelKeyRepository(MongoOperations mongo) {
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
            return replaceStored(key, stored);
        }
        try {
            return mongo.insert(ModelKeyDocument.from(key, 0L)).toDomain();
        } catch (DuplicateKeyException e) {
            throw new ConcurrentUpdateException(StoreRefusal.MODEL_KEY_STORED.with(), e);
        }
    }

    private ModelKey replaceStored(ModelKey key, long version) {
        ModelKeyDocument replacement = ModelKeyDocument.from(key, version + 1);
        Document body = new Document();
        mongo.getConverter().write(replacement, body);
        Bson stored = Filters.and(Filters.eq("_id", replacement.id()), Filters.eq(Versioned.FIELD, version));
        long matched = mongo.getCollection(ModelKeyDocument.COLLECTION)
                .replaceOne(stored, body)
                .getMatchedCount();
        if (matched == 0) {
            throw new ConcurrentUpdateException(StoreRefusal.MODEL_KEY_CHANGED.with());
        }
        return replacement.toDomain();
    }

    @Override
    public void delete(ProviderKind provider) {
        mongo.remove(Query.query(Criteria.where("_id").is(ModelKeyDocument.idOf(provider))), ModelKeyDocument.class);
    }
}
