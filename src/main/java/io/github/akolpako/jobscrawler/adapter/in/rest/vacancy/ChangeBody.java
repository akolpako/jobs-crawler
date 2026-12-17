package io.github.akolpako.jobscrawler.adapter.in.rest.vacancy;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import io.github.akolpako.jobscrawler.domain.vacancy.ClosedReason;
import io.github.akolpako.jobscrawler.domain.vacancy.StatusChange;
import io.github.akolpako.jobscrawler.domain.vacancy.VacancyStatus;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @param from         {@code null} for the entry that created the vacancy
 * @param rules        the keys of the hard rules of a move to {@code filtered}; empty otherwise and on older entries
 * @param closedReason why it was closed, on a move to {@code closed}; {@code null} otherwise and on older entries
 */
record ChangeBody(
        Instant at,
        @KeysOf(VacancyStatus.class) @Nullable String from,
        @KeysOf(VacancyStatus.class) String to,
        @KeysOf(Actor.class) String by,
        List<String> rules,
        @KeysOf(ClosedReason.class) @Nullable String closedReason) {

    static ChangeBody from(StatusChange change) {
        return new ChangeBody(
                change.at(),
                ApiKeys.ofNullable(change.from()),
                ApiKeys.of(change.to()),
                ApiKeys.of(change.by()),
                change.rules(),
                ApiKeys.ofNullable(change.closedReason()));
    }
}
