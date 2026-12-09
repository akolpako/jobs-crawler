package io.github.akolpako.jobscrawler.adapter.in.rest.config.source;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.Requests;
import io.github.akolpako.jobscrawler.domain.config.SourceLimits;
import org.jspecify.annotations.Nullable;

/** Every limit is required: a request has no defaults, so leaving a field out never resets it silently. */
record SourceLimitsUpdate(
        @Nullable Integer pagesPerQuery,
        @Nullable Integer textsPerRun,
        @Nullable Long pauseMs,
        @Nullable Integer minIntervalMinutes,
        @Nullable Integer requestsPerDay) {

    SourceLimits toDomain() {
        return new SourceLimits(
                Requests.required(pagesPerQuery, "limits.pagesPerQuery"),
                Requests.required(textsPerRun, "limits.textsPerRun"),
                Requests.required(pauseMs, "limits.pauseMs"),
                Requests.required(minIntervalMinutes, "limits.minIntervalMinutes"),
                Requests.required(requestsPerDay, "limits.requestsPerDay"));
    }
}
