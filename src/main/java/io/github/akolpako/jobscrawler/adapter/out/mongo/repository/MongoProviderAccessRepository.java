package io.github.akolpako.jobscrawler.adapter.out.mongo.repository;

import com.mongodb.client.model.Filters;
import io.github.akolpako.jobscrawler.adapter.out.mongo.ModelKeyDocument;
import io.github.akolpako.jobscrawler.adapter.out.mongo.secret.SecretCipher;
import io.github.akolpako.jobscrawler.adapter.out.mongo.secret.UnreadableSecretException;
import io.github.akolpako.jobscrawler.application.port.out.model.ProviderAccessRepository;
import io.github.akolpako.jobscrawler.application.port.out.shared.ConcurrentUpdateException;
import io.github.akolpako.jobscrawler.application.port.out.shared.StoreRefusal;
import io.github.akolpako.jobscrawler.domain.model.ApiKey;
import io.github.akolpako.jobscrawler.domain.model.ModelKey;
import io.github.akolpako.jobscrawler.domain.model.ProviderAccess;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.UnreadableKey;
import java.util.Optional;
import org.bson.Document;
import org.bson.conversions.Bson;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.event.Level;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoOperations;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

/**
 * A key is stored encrypted ({@link SecretCipher}). One that cannot be decrypted, because the master key was lost or
 * replaced, counts as not stored: it is not found, and a new key takes its place. A read says so on DEBUG only; the
 * warning is written once for a start ({@link #warnOfUnreadableKeys}).
 *
 * <p>A new key is inserted through the template, and a stored one is replaced in one step on the driver's collection,
 * guarded by its version. A reader on any instance finds either the old document or the new one, never none. On DEBUG
 * the template logs the body of an update and of a replacement, but only the field names of an insert, so it logs not
 * even the encrypted key.
 */
@Repository
public class MongoProviderAccessRepository implements ProviderAccessRepository {

    private static final Logger log = LoggerFactory.getLogger(MongoProviderAccessRepository.class);

    private final MongoOperations mongo;
    private final SecretCipher cipher;

    public MongoProviderAccessRepository(MongoOperations mongo, SecretCipher cipher) {
        this.mongo = mongo;
        this.cipher = cipher;
    }

    @Override
    public Optional<ModelKey> find(ProviderKind provider) {
        ModelKeyDocument stored = stored(ModelKeyDocument.idOf(provider));
        if (stored == null) {
            return Optional.empty();
        }
        return decrypted(provider, stored, Level.DEBUG).map(stored::toDomain);
    }

    @Override
    public Optional<UnreadableKey> findUnreadable(ProviderKind provider) {
        ModelKeyDocument stored = stored(ModelKeyDocument.idOf(provider));
        if (stored == null || decrypted(provider, stored, Level.DEBUG).isPresent()) {
            return Optional.empty();
        }
        return Optional.of(new UnreadableKey(provider, stored.hint(), stored.savedAt()));
    }

    /** Writes a {@code WARN} for each stored key that cannot be read; changes nothing. */
    public void warnOfUnreadableKeys() {
        for (ProviderKind provider : ProviderKind.values()) {
            ModelKeyDocument stored = stored(ModelKeyDocument.idOf(provider));
            if (stored != null) {
                decrypted(provider, stored, Level.WARN);
            }
        }
    }

    // Empty for a key that cannot be read; the line that says why is written at the level.
    private Optional<String> decrypted(ProviderKind provider, ModelKeyDocument stored, Level level) {
        try {
            return Optional.of(cipher.open(ModelKeyDocument.COLLECTION, stored.id(), stored.sealedKey()));
        } catch (UnreadableSecretException e) {
            log.atLevel(level)
                    .log(
                            "The stored key of {} is not read and counts as not entered: {}. Enter the key again in Settings → AI",
                            provider.display(),
                            e.getMessage());
            return Optional.empty();
        }
    }

    private @Nullable ModelKeyDocument stored(String id) {
        return mongo.findById(id, ModelKeyDocument.class);
    }

    private ModelKeyDocument sealed(ModelKey key, long version) {
        String id = ModelKeyDocument.idOf(key.provider());
        String secret = switch (key.access()) {
            case ProviderAccess.Key(ApiKey apiKey) -> apiKey.value();
        };
        return ModelKeyDocument.from(key, cipher.seal(ModelKeyDocument.COLLECTION, id, secret), version);
    }

    @Override
    public ModelKey save(ModelKey key) {
        Long stored = key.version();
        if (stored != null) {
            return replaceStored(key, stored);
        }
        try {
            mongo.insert(sealed(key, 0L));
            return key.withVersion(0L);
        } catch (DuplicateKeyException e) {
            return replaceUnreadable(key, e);
        }
    }

    private ModelKey replaceUnreadable(ModelKey key, DuplicateKeyException duplicate) {
        ModelKeyDocument stored = stored(ModelKeyDocument.idOf(key.provider()));
        if (stored == null || decrypted(key.provider(), stored, Level.DEBUG).isPresent()) {
            throw new ConcurrentUpdateException(StoreRefusal.MODEL_KEY_STORED.with(), duplicate);
        }
        return replaceStored(key, stored.version());
    }

    private ModelKey replaceStored(ModelKey key, long version) {
        ModelKeyDocument replacement = sealed(key, version + 1);
        Document body = new Document();
        mongo.getConverter().write(replacement, body);
        Bson stored = Filters.and(Filters.eq("_id", replacement.id()), Filters.eq(Versioned.FIELD, version));
        long matched = mongo.getCollection(ModelKeyDocument.COLLECTION)
                .replaceOne(stored, body)
                .getMatchedCount();
        if (matched == 0) {
            throw new ConcurrentUpdateException(StoreRefusal.MODEL_KEY_CHANGED.with());
        }
        return key.withVersion(version + 1);
    }

    @Override
    public void delete(ProviderKind provider) {
        mongo.remove(Query.query(Criteria.where("_id").is(ModelKeyDocument.idOf(provider))), ModelKeyDocument.class);
    }
}
