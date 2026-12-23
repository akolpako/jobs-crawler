package io.github.akolpako.jobscrawler.domain.fixture;

import io.github.akolpako.jobscrawler.domain.place.AliasState;
import io.github.akolpako.jobscrawler.domain.place.PlaceAlias;
import io.github.akolpako.jobscrawler.domain.place.PlaceKey;
import io.github.akolpako.jobscrawler.domain.place.SpellingLease;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** A stored spelling, {@code Zug} waiting for the agent unless set; its key follows the spelling. */
public final class PlaceAliasFixture {

    public static final Instant MET_AT = Instant.parse("2026-11-20T08:00:00Z");

    private String raw = "Zug";
    private AliasState state = new AliasState.Pending();
    private Actor by = Actor.SYSTEM;
    private @Nullable Long version = 0L;

    private PlaceAliasFixture() {}

    public static PlaceAliasFixture create() {
        return new PlaceAliasFixture();
    }

    /** A spelling not stored yet. */
    public PlaceAliasFixture unsaved() {
        this.version = null;
        return this;
    }

    public PlaceAliasFixture withRaw(String raw) {
        this.raw = raw;
        return this;
    }

    /** Waiting for the agent and held by batch {@code batchId} until {@code until}. */
    public PlaceAliasFixture leased(String batchId, Instant until) {
        this.state = new AliasState.Pending(new SpellingLease(batchId, until));
        return this;
    }

    /** Marked by the agent with the places {@code placeIds}. */
    public PlaceAliasFixture resolved(String... placeIds) {
        return markedByAgent(new AliasState.Resolved(List.of(placeIds)));
    }

    /** Marked by the user with the places {@code placeIds}. */
    public PlaceAliasFixture resolvedByUser(String... placeIds) {
        resolved(placeIds);
        this.by = Actor.USER;
        return this;
    }

    /** A spelling whose mark the user took off. */
    public PlaceAliasFixture waitingByUser() {
        this.state = new AliasState.Pending();
        this.by = Actor.USER;
        return this;
    }

    public PlaceAliasFixture remote() {
        return markedByAgent(new AliasState.Remote());
    }

    public PlaceAliasFixture unsure() {
        return markedByAgent(new AliasState.Unsure());
    }

    public PlaceAliasFixture ambiguous() {
        return markedByAgent(new AliasState.Ambiguous());
    }

    /** A spelling the user decided gets no place. */
    public PlaceAliasFixture noPlace() {
        this.state = new AliasState.NoPlace();
        this.by = Actor.USER;
        return this;
    }

    public PlaceAlias build() {
        return new PlaceAlias(PlaceKey.of(raw).orElseThrow(), raw, state, by, MET_AT, version);
    }

    private PlaceAliasFixture markedByAgent(AliasState marked) {
        this.state = marked;
        this.by = Actor.AGENT;
        return this;
    }
}
