package io.github.akolpako.jobscrawler.application.port.in.place;

import io.github.akolpako.jobscrawler.domain.place.PlaceRefusal;
import io.github.akolpako.jobscrawler.domain.place.PlaceStep;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.util.List;
import java.util.Objects;

/** What a spelling stands for, as the agent or the user marks it. */
public sealed interface PlaceAnswer {

    /**
     * One place, or several for a spelling naming several. Each is a path from the country down, or from a known
     * place down; a known place alone is a path of one step by its id.
     */
    record Located(List<List<PlaceStep>> paths) implements PlaceAnswer {

        public Located {
            paths = List.copyOf(Objects.requireNonNull(paths, "paths").stream()
                    .map(List::copyOf)
                    .toList());
            if (paths.isEmpty() || paths.stream().anyMatch(List::isEmpty)) {
                throw new InvalidValueException(PlaceRefusal.SPELLING_PLACES.with());
            }
        }
    }

    record Remote() implements PlaceAnswer {}

    record Unsure() implements PlaceAnswer {}

    record Ambiguous() implements PlaceAnswer {}
}
