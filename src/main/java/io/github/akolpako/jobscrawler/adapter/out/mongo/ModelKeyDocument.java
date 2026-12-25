package io.github.akolpako.jobscrawler.adapter.out.mongo;

import io.github.akolpako.jobscrawler.domain.model.ApiKey;
import io.github.akolpako.jobscrawler.domain.model.KeyCheck;
import io.github.akolpako.jobscrawler.domain.model.KeyCheckOutcome;
import io.github.akolpako.jobscrawler.domain.model.ModelKey;
import io.github.akolpako.jobscrawler.domain.model.OfferedModels;
import io.github.akolpako.jobscrawler.domain.model.ProviderAccess;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * The key of one provider, by the provider's key as {@code _id}. It stays on this machine: neither the export, nor an
 * import, nor {@code scripts/backup.sh} touches this collection.
 *
 * @param sealedKey    the key, encrypted; {@code null} only in a document this server did not write
 * @param hint         the last characters of the key, for a client that must not see the key
 * @param checkedAt    {@code null} until the server asks the provider about the key
 * @param checkOutcome {@code null} until the server asks the provider about the key
 * @param modelsAt     when the provider last accepted the key; {@code null} before that and after it refused it
 * @param models       what the provider offered the key then; {@code null} with {@code modelsAt}
 * @param shape        {@link #SHAPE}; absent in documents of older servers
 * @param version      set by the repository, not by Spring: an insert of Spring would start it at 0 again
 */
@Document(ModelKeyDocument.COLLECTION)
public record ModelKeyDocument(
        @Id String id,
        @Nullable SealedKeyDocument sealedKey,
        String hint,
        Instant savedAt,
        @Nullable Instant checkedAt,
        @Nullable String checkOutcome,
        @Nullable Instant modelsAt,
        @Nullable List<OfferedModelDocument> models,
        @Nullable Integer shape,
        long version) {

    /** A key stored next to the choice of models per task: no step gives such a key a plan its user did not save. */
    public static final int SHAPE = 2;

    public static final String COLLECTION = "model_keys";

    public static String idOf(ProviderKind provider) {
        return Keys.of(provider);
    }

    public static ModelKeyDocument from(ModelKey key, SealedKeyDocument sealedKey, long version) {
        KeyCheck check = key.check();
        OfferedModels offered = key.offered();
        return new ModelKeyDocument(
                idOf(key.provider()),
                sealedKey,
                key.hint(),
                key.savedAt(),
                check == null ? null : check.at(),
                check == null ? null : Keys.of(check.outcome()),
                offered == null ? null : offered.checkedAt(),
                offered == null
                        ? null
                        : offered.models().stream()
                                .map(OfferedModelDocument::from)
                                .toList(),
                SHAPE,
                version);
    }

    // A document the domain refuses is a fault of the store, not of a client; its message names no part of the key.
    public ModelKey toDomain(String key) {
        try {
            return new ModelKey(
                    Keys.parse(ProviderKind.class, id),
                    ProviderAccess.of(new ApiKey(key)),
                    savedAt,
                    check(),
                    offered(),
                    version);
        } catch (InvalidValueException e) {
            throw new IllegalStateException(e.getMessage(), e);
        }
    }

    private @Nullable KeyCheck check() {
        Instant at = checkedAt;
        String outcome = checkOutcome;
        if (at == null || outcome == null) {
            return null;
        }
        return new KeyCheck(at, Keys.parse(KeyCheckOutcome.class, outcome));
    }

    private @Nullable OfferedModels offered() {
        Instant at = modelsAt;
        List<OfferedModelDocument> offered = models;
        if (at == null || offered == null) {
            return null;
        }
        return new OfferedModels(
                at, offered.stream().map(OfferedModelDocument::toDomain).toList());
    }

    /** Short: the record's own text would hold the encrypted key and every model. */
    @Override
    public String toString() {
        return "ModelKeyDocument[id=" + id + ", hint=" + hint + ", version=" + version + "]";
    }
}
