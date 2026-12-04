package io.github.akolpako.jobscrawler.domain.place;

import io.github.akolpako.jobscrawler.domain.shared.Message;
import io.github.akolpako.jobscrawler.domain.shared.MessageKey;
import java.util.Locale;

/** Refusals of a place, its spellings and its paths. */
public enum PlaceRefusal implements MessageKey {
    STEP_ID_OR_KIND,
    STEP_ID_ONLY,
    STEP_NEEDS_CODE,
    STEP_NEEDS_NAME,
    RESOLVED_EMPTY,
    NAME_TOO_LONG,
    NAME_NO_LETTERS,
    COUNTRY_NO_PARENT,
    NEEDS_PARENT,
    UNDER_BY_KIND,
    COUNTRY_FIXED,
    IN_ITSELF,
    UNKNOWN_COUNTRY,
    UNKNOWN_REGION,
    WRONG_PARENT,
    REGION_CODE_PREFIX,
    COUNTRY_CODE,
    REGION_CODE,
    NO_CODE,
    NO_PLACE_IN,
    EMPTY_SEARCH,
    EMPTY_PATH,
    UNKNOWN_PLACE,
    COUNTRY_STARTS,
    PATH_START,
    NO_REGION,
    NOT_IN,
    NOT_COUNTRY_TOWNS,
    TOWNS_DOWNLOADING,
    SELF_MERGE,
    MERGE_KINDS,
    MERGE_COUNTRIES,
    SPELLING_PLACES,
    HOLDS,
    HOLDS_USED,
    USED,
    HAS_VACANCIES,
    HAS_SPELLINGS,
    HAS_PLACES,
    LIST_TWO,
    LIST_THREE,
    LIST_HEAD,
    KIND_COUNTRY,
    KIND_REGION,
    KIND_CITY,
    KIND_DISTRICT;

    @Override
    public String key() {
        return "place." + name().toLowerCase(Locale.ROOT);
    }

    /** The name of a kind of place in the user's language. */
    public static Message kind(PlaceKind kind) {
        return switch (kind) {
            case COUNTRY -> KIND_COUNTRY.with();
            case REGION -> KIND_REGION.with();
            case CITY -> KIND_CITY.with();
            case DISTRICT -> KIND_DISTRICT.with();
        };
    }
}
