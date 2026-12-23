package io.github.akolpako.jobscrawler.adapter.in.rest.place;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.domain.place.AliasState;
import io.github.akolpako.jobscrawler.domain.place.PlaceAlias;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import java.time.Instant;
import java.util.List;

/**
 * A spelling of the sites.
 *
 * @param key      the key of the spelling, which finds it
 * @param raw      the spelling as first met
 * @param state    {@code pending}, {@code resolved}, {@code remote}, {@code unsure}, {@code ambiguous} or
 *                 {@code no_place}
 * @param placeIds the places of a resolved spelling; empty otherwise
 * @param by       who set the state
 * @param at       when the state was set
 */
record SpellingBody(
        String key,
        String raw,
        @KeysOf(AliasState.AliasKind.class) String state,
        List<String> placeIds,
        @KeysOf(Actor.class) String by,
        Instant at) {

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
