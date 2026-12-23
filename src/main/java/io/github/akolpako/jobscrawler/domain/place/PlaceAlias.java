package io.github.akolpako.jobscrawler.domain.place;

import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A spelling of a place as the sites write it, one for all vacancies whose city has its {@linkplain PlaceKey key}. A
 * name found in several regions is therefore {@link AliasState.Ambiguous} rather than marked by one vacancy: that
 * would give a wrong place to all the others.
 *
 * @param key     the key of the spelling, unique
 * @param raw     the spelling as first met
 * @param by      who set the state: the system for a new spelling and for one the server found the place of, the
 *                agent or the user
 * @param at      when the state was set
 * @param version {@code null} until stored
 */
public record PlaceAlias(
        String key,
        String raw,
        AliasState state,
        Actor by,
        Instant at,
        @Nullable Long version) {

    public PlaceAlias {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(raw, "raw");
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(by, "by");
        Objects.requireNonNull(at, "at");
        if (!PlaceKey.of(raw).map(key::equals).orElse(false)) {
            throw new IllegalArgumentException("The key of spelling '" + raw + "' is not " + key);
        }
    }

    /**
     * A spelling met for the first time, waiting for a place.
     *
     * @throws InvalidValueException when {@code raw} has no letter
     */
    public static PlaceAlias first(String raw, Instant now) {
        String key = PlaceKey.of(raw).orElseThrow(() -> new InvalidValueException(PlaceRefusal.NO_PLACE_IN.with(raw)));
        return new PlaceAlias(key, raw.strip(), new AliasState.Pending(), Actor.SYSTEM, now, null);
    }

    /** The spelling in {@code next} state, set by {@code who}. */
    public PlaceAlias marked(AliasState next, Actor who, Instant now) {
        return new PlaceAlias(key, raw, next, who, now, version);
    }

    /**
     * Whether it is left to the user: the agent could not mark it, or the user took its mark off. The latter also
     * waits for the next evaluation, unlike a new spelling, which is the agent's alone.
     */
    public boolean leftToUser() {
        return switch (state) {
            case AliasState.Unsure _, AliasState.Ambiguous _ -> true;
            case AliasState.Pending _ -> by == Actor.USER;
            case AliasState.Resolved _, AliasState.Remote _, AliasState.NoPlace _ -> false;
        };
    }

    /** Whether it waits for the agent and no batch holds it: none took it, or the lease ran out. */
    public boolean free(Instant now) {
        return state instanceof AliasState.Pending(SpellingLease lease) && (lease == null || !lease.unexpired(now));
    }

    /** Whether batch {@code batchId} holds it and may mark it. */
    public boolean leasedTo(String batchId, Instant now) {
        return state instanceof AliasState.Pending(SpellingLease lease)
                && lease != null
                && lease.batchId().equals(batchId)
                && lease.unexpired(now);
    }

    /**
     * The spelling handed to a batch of the agent.
     *
     * @throws IllegalStateException when it is not {@linkplain #free free}
     */
    public PlaceAlias lease(SpellingLease lease, Instant now) {
        if (!free(now)) {
            throw new IllegalStateException("Spelling " + key + " is marked or held by another batch");
        }
        return new PlaceAlias(key, raw, new AliasState.Pending(lease), by, at, version);
    }

    /** The spelling free again for the next batch; unchanged when batch {@code batchId} does not hold it. */
    public PlaceAlias released(String batchId, Instant now) {
        if (!leasedTo(batchId, now)) {
            return this;
        }
        return new PlaceAlias(key, raw, new AliasState.Pending(), by, at, version);
    }

    /** The spelling with place {@code from} replaced by {@code to}; unchanged when it does not name {@code from}. */
    public PlaceAlias replacePlace(String from, String to) {
        if (!(state instanceof AliasState.Resolved resolved)
                || !resolved.placeIds().contains(from)) {
            return this;
        }
        return new PlaceAlias(key, raw, resolved.replace(from, to), by, at, version);
    }

    /** The spelling as stored with {@code storedVersion}. For repositories only. */
    public PlaceAlias stored(long storedVersion) {
        return new PlaceAlias(key, raw, state, by, at, storedVersion);
    }
}
