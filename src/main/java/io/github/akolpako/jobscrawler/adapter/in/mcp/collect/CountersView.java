package io.github.akolpako.jobscrawler.adapter.in.mcp.collect;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.akolpako.jobscrawler.domain.run.RunCounters;

/** Collect runs fill the first eight counters, evaluation runs {@code taken} and {@code submitted}. */
record CountersView(
        int found,
        @JsonProperty("new") int unseen,
        int titleRejected,
        int saved,
        int fetched,
        int requests,
        int closed,
        int merged,
        int taken,
        int submitted) {

    static CountersView from(RunCounters counters) {
        return new CountersView(
                counters.found(),
                counters.unseen(),
                counters.titleRejected(),
                counters.saved(),
                counters.fetched(),
                counters.requests(),
                counters.closed(),
                counters.merged(),
                counters.taken(),
                counters.submitted());
    }
}
