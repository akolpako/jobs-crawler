package io.github.akolpako.jobscrawler.adapter.in.rest.place;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.InvalidRequestException;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.Requests;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestRefusal;
import io.github.akolpako.jobscrawler.application.port.in.place.PlaceAnswer;
import java.util.List;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;

/**
 * Marks a spelling: with places, each a path of steps (a known place is a path of its id alone), as remote work,
 * or as getting no place. Exactly one of the three is given.
 *
 * @param remote  {@code true} for remote work
 * @param noPlace {@code true} when the spelling gets no place: it names none, or its place does not matter
 */
record ResolveRequest(
        @Nullable String key,
        @Nullable List<List<StepRequest>> paths,
        @Nullable Boolean remote,
        @Nullable Boolean noPlace) {

    PlaceAnswer toAnswer() {
        List<List<StepRequest>> given = paths == null ? List.of() : paths;
        boolean hasPaths = !given.isEmpty();
        boolean isRemote = Boolean.TRUE.equals(remote);
        boolean hasNoPlace = Boolean.TRUE.equals(noPlace);
        if (Stream.of(hasPaths, isRemote, hasNoPlace).filter(chosen -> chosen).count() != 1) {
            throw new InvalidRequestException(RestRefusal.PATHS_OR_REMOTE.with());
        }
        if (isRemote) {
            return new PlaceAnswer.Remote();
        }
        if (hasNoPlace) {
            return new PlaceAnswer.NoPlace();
        }
        return Requests.build(
                RestRefusal.INVALID_PATH,
                () -> new PlaceAnswer.Located(given.stream()
                        .map(path -> path.stream().map(StepRequest::toStep).toList())
                        .toList()));
    }
}
