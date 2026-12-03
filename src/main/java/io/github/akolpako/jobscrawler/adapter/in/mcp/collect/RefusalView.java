package io.github.akolpako.jobscrawler.adapter.in.mcp.collect;

import io.github.akolpako.jobscrawler.domain.run.RunRefusal;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The answer that blocked a run.
 *
 * @param request          the number of the refused request in the run, retries included, from 1
 * @param secondsFromStart seconds from the start of the run to the refusal
 * @param headers          the names of the answer's headers, without values
 */
public record RefusalView(int request, long secondsFromStart, List<String> headers) {

    static @Nullable RefusalView from(@Nullable RunRefusal refusal) {
        return refusal == null
                ? null
                : new RefusalView(refusal.request(), refusal.secondsFromStart(), refusal.headers());
    }
}
