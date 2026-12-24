package io.github.akolpako.jobscrawler.domain.place;

import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.Texts;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * A place of the tree. A country is known by its ISO 3166 alpha-2 code and named by it in English; a region by its
 * ISO 3166-2 code, which starts with the code of its country, so a second region of one code is never made. Cities
 * and districts have no code and are told apart by their name under their parent. The name is the one used in the
 * place itself ({@code Zürich}) or, for a place made from what the server knows, the name given there: by GeoNames for
 * a city ({@code Geneva}), by Unicode CLDR for a region, in English unless a city of the region has one of its names.
 *
 * @param id                  {@code null} until stored
 * @param code                {@code null} for a city or a district
 * @param parentId            {@code null} for a country
 * @param possibleDuplicateOf a place of the same kind in the same country with a similar name when this one was
 *                            made; {@code null} when there was none, the user said they differ, or the directory of
 *                            the server knows them as different towns, which it may learn only later
 * @param by                  who made it: the agent, the user, or the server for a spelling it recognised itself
 * @param version             {@code null} until stored
 */
public record Place(
        @Nullable String id,
        PlaceKind kind,
        String name,
        @Nullable String code,
        @Nullable String parentId,
        @Nullable String possibleDuplicateOf,
        Actor by,
        Instant createdAt,
        @Nullable Long version) {

    /** Names are shorter than this. */
    public static final int MAX_NAME = 80;

    private static final Set<String> COUNTRIES = Set.of(Locale.getISOCountries());
    private static final Pattern REGION_CODE = Pattern.compile("[A-Z]{2}-[A-Z0-9]{1,3}");

    public Place {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(by, "by");
        Objects.requireNonNull(createdAt, "createdAt");
        name = Texts.requireNonBlank(name, "name").strip();
        if (name.length() >= MAX_NAME) {
            throw new InvalidValueException(PlaceRefusal.NAME_TOO_LONG.with(MAX_NAME, name));
        }
        if (PlaceKey.of(name).isEmpty()) {
            throw new InvalidValueException(PlaceRefusal.NAME_NO_LETTERS.with(name));
        }
        code = code == null || code.isBlank() ? null : code.strip().toUpperCase(Locale.ROOT);
        checkCode(kind, code);
        if ((kind == PlaceKind.COUNTRY) != (parentId == null)) {
            throw new InvalidValueException(
                    kind == PlaceKind.COUNTRY
                            ? PlaceRefusal.COUNTRY_NO_PARENT.with()
                            : PlaceRefusal.NEEDS_PARENT.with(PlaceRefusal.kind(kind)));
        }
    }

    /** A country by its ISO 3166 alpha-2 code, named in English. */
    public static Place country(String code, Actor by, Instant now) {
        String upper = Texts.requireNonBlank(code, "code").strip().toUpperCase(Locale.ROOT);
        return new Place(null, PlaceKind.COUNTRY, countryName(upper), upper, null, null, by, now, null);
    }

    /**
     * A new place in {@code parent}, as a step by kind names it.
     *
     * @throws InvalidValueException when the step is by id or names a country, the kind cannot stand in the parent's
     *                               kind, or a region's code is not one of ISO 3166-2 ({@link Regions}) or does not
     *                               start with the code of its country
     */
    public static Place under(Place parent, PlaceStep step, Actor by, Instant now) {
        PlaceKind kind = step.kind();
        String name = step.name();
        if (kind == null || name == null || kind == PlaceKind.COUNTRY) {
            throw new InvalidValueException(PlaceRefusal.UNDER_BY_KIND.with());
        }
        if (kind == PlaceKind.REGION) {
            requireKnownRegion(step.code());
        }
        Place place = new Place(null, kind, name, step.code(), requireStored(parent), null, by, now, null);
        place.checkParent(parent);
        return place;
    }

    /**
     * The place with a new name or parent; its id, code, author and vacancies stay. A country takes neither: its
     * name, its code and the codes of its regions come together from the code.
     *
     * @param newName   {@code null} keeps the name
     * @param newParent the parent after the change, the same one when it does not move
     */
    public Place edited(@Nullable String newName, Place newParent) {
        if (kind == PlaceKind.COUNTRY) {
            throw new InvalidValueException(PlaceRefusal.COUNTRY_FIXED.with());
        }
        String newParentId = newParent.id();
        if (newParentId != null && newParentId.equals(id)) {
            throw new InvalidValueException(PlaceRefusal.IN_ITSELF.with());
        }
        Place place = new Place(
                id,
                kind,
                newName == null ? name : newName,
                code,
                requireStored(newParent),
                possibleDuplicateOf,
                by,
                createdAt,
                version);
        place.checkParent(newParent);
        return place;
    }

    /** The user says this place and the similar one are different places. */
    public Place distinct() {
        return new Place(id, kind, name, code, parentId, null, by, createdAt, version);
    }

    /** Marks the place as possibly the same as {@code other}; {@code null} clears the mark. */
    public Place likely(@Nullable String other) {
        return new Place(id, kind, name, code, parentId, other, by, createdAt, version);
    }

    /** The place as stored under {@code storedId} with {@code storedVersion}. For repositories only. */
    public Place stored(String storedId, long storedVersion) {
        return new Place(storedId, kind, name, code, parentId, possibleDuplicateOf, by, createdAt, storedVersion);
    }

    /** The key of the name ({@link PlaceKey}): places under one parent have different keys. */
    public String nameKey() {
        return PlaceKey.of(name).orElseThrow();
    }

    /** The English name of a country by its ISO 3166 alpha-2 code. */
    public static String countryName(String code) {
        if (!COUNTRIES.contains(code)) {
            throw new InvalidValueException(PlaceRefusal.UNKNOWN_COUNTRY.with(code));
        }
        return Locale.of("", code).getDisplayCountry(Locale.ENGLISH);
    }

    /**
     * @throws InvalidValueException when {@code code} is no first-level region of ISO 3166-2 that {@link Regions}
     *                               knows
     */
    public static void requireKnownRegion(@Nullable String code) {
        if (code == null || !Regions.exists(code)) {
            throw new InvalidValueException(PlaceRefusal.UNKNOWN_REGION.with(String.valueOf(code)));
        }
    }

    private void checkParent(Place parent) {
        if (!kind.parents().contains(parent.kind())) {
            throw new InvalidValueException(PlaceRefusal.WRONG_PARENT.with(
                    PlaceRefusal.kind(kind), PlaceRefusal.kind(parent.kind()), parent.name()));
        }
        String parentCode = parent.code();
        if (kind == PlaceKind.REGION && (parentCode == null || code == null || !code.startsWith(parentCode + "-"))) {
            throw new InvalidValueException(
                    PlaceRefusal.REGION_CODE_PREFIX.with(String.valueOf(code), name, String.valueOf(parentCode)));
        }
    }

    private static void checkCode(PlaceKind kind, @Nullable String code) {
        boolean valid = switch (kind) {
            case COUNTRY -> code != null && COUNTRIES.contains(code);
            case REGION -> code != null && REGION_CODE.matcher(code).matches();
            case CITY, DISTRICT -> code == null;
        };
        if (valid) {
            return;
        }
        throw new InvalidValueException(
                switch (kind) {
                    case COUNTRY -> PlaceRefusal.COUNTRY_CODE.with(String.valueOf(code));
                    case REGION -> PlaceRefusal.REGION_CODE.with(String.valueOf(code));
                    case CITY, DISTRICT -> PlaceRefusal.NO_CODE.with(PlaceRefusal.kind(kind), String.valueOf(code));
                });
    }

    private static String requireStored(Place parent) {
        return Objects.requireNonNull(parent.id(), "the parent place is stored");
    }

    private static String key(PlaceKind kind) {
        return kind.name().toLowerCase(Locale.ROOT);
    }
}
