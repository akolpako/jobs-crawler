package io.github.akolpako.jobscrawler.adapter.in.rest.config;

import io.github.akolpako.jobscrawler.domain.config.SourceLimits;

record SourceLimitsBody(int pagesPerQuery, int textsPerRun, long pauseMs, int minIntervalMinutes, int requestsPerDay) {

    static SourceLimitsBody from(SourceLimits limits) {
        return new SourceLimitsBody(
                limits.pagesPerQuery(),
                limits.textsPerRun(),
                limits.pauseMs(),
                limits.minIntervalMinutes(),
                limits.requestsPerDay());
    }
}
