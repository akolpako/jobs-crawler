package io.github.akolpako.jobscrawler.adapter.out.mongo;

import io.github.akolpako.jobscrawler.domain.place.AliasState;
import io.github.akolpako.jobscrawler.domain.place.AliasState.AliasKind;
import io.github.akolpako.jobscrawler.domain.place.PlaceAlias;
import io.github.akolpako.jobscrawler.domain.place.SpellingLease;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.mapping.Document;

/**
 * A spelling of a place, stored under its key. The state is flat: {@code placeIds} only with {@code resolved}.
 *
 * @param placeIds     the places of a resolved spelling; absent otherwise
 * @param leaseBatchId the batch of the agent a pending spelling was handed to; absent otherwise, and in documents
 *                     from before leases
 * @param leaseUntil   the end of that lease; absent with {@code leaseBatchId}
 */
@Document(PlaceAliasDocument.COLLECTION)
public record PlaceAliasDocument(
        @Id String key,
        String raw,
        String state,
        @Nullable List<String> placeIds,
        @Nullable String leaseBatchId,
        @Nullable Instant leaseUntil,
        String by,
        Instant at,
        @Version @Nullable Long version) {

    public static final String COLLECTION = "place_aliases";

    public static PlaceAliasDocument from(PlaceAlias alias) {
        AliasState state = alias.state();
        SpellingLease lease = state instanceof AliasState.Pending pending ? pending.lease() : null;
        return new PlaceAliasDocument(
                alias.key(),
                alias.raw(),
                Keys.of(state.kind()),
                state instanceof AliasState.Resolved resolved ? resolved.placeIds() : null,
                lease == null ? null : lease.batchId(),
                lease == null ? null : lease.until(),
                Keys.of(alias.by()),
                alias.at(),
                alias.version());
    }

    public PlaceAlias toDomain() {
        return new PlaceAlias(key, raw, aliasState(), Keys.parse(Actor.class, by), at, version);
    }

    private @Nullable SpellingLease lease() {
        String batchId = leaseBatchId;
        Instant until = leaseUntil;
        if (batchId == null && until == null) {
            return null;
        }
        if (batchId == null || until == null) {
            throw new IllegalArgumentException("Spelling " + key + " has half a lease");
        }
        return new SpellingLease(batchId, until);
    }

    private AliasState aliasState() {
        List<String> places = placeIds;
        return switch (Keys.parse(AliasKind.class, state)) {
            case PENDING -> new AliasState.Pending(lease());
            case RESOLVED -> new AliasState.Resolved(places == null ? List.of() : places);
            case REMOTE -> new AliasState.Remote();
            case UNSURE -> new AliasState.Unsure();
            case AMBIGUOUS -> new AliasState.Ambiguous();
            case NO_PLACE -> new AliasState.NoPlace();
        };
    }
}
