package io.github.akolpako.jobscrawler.application.place;

import java.util.List;

/** What the directory says of a spelling. Only a found place is stored; the other two answers leave it waiting. */
sealed interface Recognition {

    /** @param rule what the place was chosen by */
    record Found(DirectoryPlace place, Rule rule) implements Recognition {}

    /**
     * The directory has the name, but cannot tell which place is meant, or not yet.
     *
     * @param candidates the towns and regions of the countries of search that have the name, villages and
     *                   sections of cities included, larger towns first
     */
    record Ambiguous(List<DirectoryPlace> candidates) implements Recognition {

        public Ambiguous {
            candidates = List.copyOf(candidates);
        }
    }

    /** The directory has no town or region of the name in the countries of search, or the name is a country's. */
    record NotFound() implements Recognition {}

    /** What a place is chosen by; {@link PlaceRecognizer} describes them. */
    enum Rule {
        LARGE_CITY,
        ONLY_TOWN,
        REGION,
        NAMED_REGION,
        NAMED_COUNTRY
    }
}
