package io.github.akolpako.jobscrawler.adapter.in.rest.place;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.InvalidRequestException;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.Requests;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.RestRefusal;
import io.github.akolpako.jobscrawler.application.port.in.place.PlaceAnswer;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Marks a spelling: with places, each a path of steps (a known place is a path of its id alone), or as remote work.
 *
 * @param remote {@code true} for remote work, without paths
 */
record ResolveRequest(
        @Nullable String key,
        @Nullable List<List<StepRequest>> paths,
        @Nullable Boolean remote) {

    PlaceAnswer toAnswer() {
        List<List<StepRequest>> given = paths;
        boolean hasPaths = given != null && !given.isEmpty();
        if (Boolean.TRUE.equals(remote) && !hasPaths) {
            return new PlaceAnswer.Remote();
        }
        if (Boolean.TRUE.equals(remote) || given == null || given.isEmpty()) {
            throw new InvalidRequestException(RestRefusal.PATHS_OR_REMOTE.with());
        }
        return Requests.build(
                RestRefusal.INVALID_PATH,
                () -> new PlaceAnswer.Located(given.stream()
                        .map(path -> path.stream().map(StepRequest::toStep).toList())
                        .toList()));
    }
}
