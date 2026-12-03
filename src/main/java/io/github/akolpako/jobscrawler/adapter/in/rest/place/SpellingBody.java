package io.github.akolpako.jobscrawler.adapter.in.rest.place;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.domain.place.PlaceAlias;
import java.time.Instant;
import java.util.List;

/**
 * A spelling of the sites.
 *
 * @param key      the key of the spelling, which finds it
 * @param raw      the spelling as first met
 * @param state    {@code pending}, {@code resolved}, {@code remote}, {@code unsure} or {@code ambiguous}
 * @param placeIds the places of a resolved spelling; empty otherwise
 * @param by       who set the state
 * @param at       when the state was set
 */
record SpellingBody(String key, String raw, String state, List<String> placeIds, String by, Instant at) {

    static SpellingBody from(PlaceAlias alias) {
        return new SpellingBody(
                alias.key(),
                alias.raw(),
                ApiKeys.of(alias.state().kind()),
                alias.state().placeIds(),
                ApiKeys.of(alias.by()),
                alias.at());
    }
}
