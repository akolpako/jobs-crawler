package io.github.akolpako.jobscrawler.adapter.in.rest.vacancy;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.domain.vacancy.StatusChange;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @param from  {@code null} for the entry that created the vacancy
 * @param rules the keys of the hard rules of a move to {@code filtered}; empty otherwise and on older entries
 */
record ChangeBody(Instant at, @Nullable String from, String to, String by, List<String> rules) {

    static ChangeBody from(StatusChange change) {
        return new ChangeBody(
                change.at(),
                ApiKeys.ofNullable(change.from()),
                ApiKeys.of(change.to()),
                ApiKeys.of(change.by()),
                change.rules());
    }
}
