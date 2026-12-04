package io.github.akolpako.jobscrawler.domain.place;

import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import io.github.akolpako.jobscrawler.domain.shared.Message;
import org.jspecify.annotations.Nullable;

/**
 * One step of a path to a place, from the country down: a known place by its id, or a place by its kind with the
 * code of a country or a region and the name of anything but a country.
 *
 * @param id   a known place; {@code null} for a step by kind
 * @param kind {@code null} for a step by id
 * @param code the ISO code of a country or a region; {@code null} otherwise
 * @param name the name of a region, a city or a district; {@code null} for a country and a step by id
 */
public record PlaceStep(
        @Nullable String id,
        @Nullable PlaceKind kind,
        @Nullable String code,
        @Nullable String name) {

    public PlaceStep {
        if ((id == null) == (kind == null)) {
            throw new InvalidValueException(PlaceRefusal.STEP_ID_OR_KIND.with());
        }
        if (id != null && (code != null || name != null)) {
            throw new InvalidValueException(PlaceRefusal.STEP_ID_ONLY.with(id));
        }
        if (kind == PlaceKind.COUNTRY || kind == PlaceKind.REGION) {
            requireText(code, PlaceRefusal.STEP_NEEDS_CODE.with(PlaceRefusal.kind(kind)));
        }
        if (kind != null && kind != PlaceKind.COUNTRY) {
            requireText(name, PlaceRefusal.STEP_NEEDS_NAME.with(PlaceRefusal.kind(kind)));
        }
    }

    public static PlaceStep known(String id) {
        return new PlaceStep(id, null, null, null);
    }

    public static PlaceStep country(String code) {
        return new PlaceStep(null, PlaceKind.COUNTRY, code, null);
    }

    public static PlaceStep region(String code, String name) {
        return new PlaceStep(null, PlaceKind.REGION, code, name);
    }

    public static PlaceStep city(String name) {
        return new PlaceStep(null, PlaceKind.CITY, null, name);
    }

    public static PlaceStep district(String name) {
        return new PlaceStep(null, PlaceKind.DISTRICT, null, name);
    }

    private static void requireText(@Nullable String value, Message refusal) {
        if (value == null || value.isBlank()) {
            throw new InvalidValueException(refusal);
        }
    }
}
