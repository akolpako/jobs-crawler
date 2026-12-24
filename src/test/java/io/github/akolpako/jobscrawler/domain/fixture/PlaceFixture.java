package io.github.akolpako.jobscrawler.domain.fixture;

import io.github.akolpako.jobscrawler.domain.place.Place;
import io.github.akolpako.jobscrawler.domain.place.PlaceKind;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * A stored place. The defaults make a small tree: {@link #country()} Switzerland ({@value #SWITZERLAND}),
 * {@link #region()} Zug ({@value #ZUG_REGION}) in it, {@link #city()} Zug ({@value #ZUG}) in the region and
 * {@link #district()} Oerlikon in a city {@value #ZURICH}.
 */
public final class PlaceFixture {

    public static final String SWITZERLAND = "place-ch";
    public static final String ZUG_REGION = "place-ch-zg";
    public static final String ZUG = "place-zug";
    public static final String ZURICH = "place-zurich";
    public static final Instant CREATED_AT = Instant.parse("2026-11-20T08:00:00Z");

    private @Nullable String id;
    private PlaceKind kind;
    private String name;
    private @Nullable String code;
    private @Nullable String parentId;
    private @Nullable String possibleDuplicateOf;
    private Actor by = Actor.AGENT;
    private Instant createdAt = CREATED_AT;
    private @Nullable Long version = 0L;

    private PlaceFixture(String id, PlaceKind kind, String name, @Nullable String code, @Nullable String parentId) {
        this.id = id;
        this.kind = kind;
        this.name = name;
        this.code = code;
        this.parentId = parentId;
    }

    public static PlaceFixture country() {
        return new PlaceFixture(SWITZERLAND, PlaceKind.COUNTRY, "Switzerland", "CH", null);
    }

    public static PlaceFixture region() {
        return new PlaceFixture(ZUG_REGION, PlaceKind.REGION, "Zug", "CH-ZG", SWITZERLAND);
    }

    public static PlaceFixture city() {
        return new PlaceFixture(ZUG, PlaceKind.CITY, "Zug", null, ZUG_REGION);
    }

    public static PlaceFixture district() {
        return new PlaceFixture("place-oerlikon", PlaceKind.DISTRICT, "Oerlikon", null, ZURICH);
    }

    /** A place not stored yet. */
    public PlaceFixture unsaved() {
        this.id = null;
        this.version = null;
        return this;
    }

    public PlaceFixture withId(String id) {
        this.id = id;
        return this;
    }

    public PlaceFixture withName(String name) {
        this.name = name;
        return this;
    }

    /** A country's name follows its code, so a country with another code needs its name too. */
    public PlaceFixture withCode(@Nullable String code) {
        this.code = code;
        return this;
    }

    public PlaceFixture withParentId(@Nullable String parentId) {
        this.parentId = parentId;
        return this;
    }

    public PlaceFixture withPossibleDuplicateOf(@Nullable String possibleDuplicateOf) {
        this.possibleDuplicateOf = possibleDuplicateOf;
        return this;
    }

    public PlaceFixture withBy(Actor by) {
        this.by = by;
        return this;
    }

    public PlaceFixture withCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
        return this;
    }

    public PlaceFixture withVersion(@Nullable Long version) {
        this.version = version;
        return this;
    }

    public Place build() {
        return new Place(id, kind, name, code, parentId, possibleDuplicateOf, by, createdAt, version);
    }
}
