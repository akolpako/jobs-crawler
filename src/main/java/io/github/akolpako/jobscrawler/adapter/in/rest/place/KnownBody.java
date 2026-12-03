package io.github.akolpako.jobscrawler.adapter.in.rest.place;

import io.github.akolpako.jobscrawler.application.port.in.place.KnownMatch;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A stored place a search found.
 *
 * @param matched the other name it was found by ({@code Lucerne}); {@code null} when its own name matched
 */
record KnownBody(String id, @Nullable String matched) {

    static KnownBody from(KnownMatch match) {
        return new KnownBody(Objects.requireNonNull(match.place().id(), "a stored place has an id"), match.matched());
    }
}
