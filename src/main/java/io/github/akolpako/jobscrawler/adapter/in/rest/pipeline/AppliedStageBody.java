package io.github.akolpako.jobscrawler.adapter.in.rest.pipeline;

import org.jspecify.annotations.Nullable;

/** @param total every application, also those sent outside the pipeline */
record AppliedStageBody(
        String key,
        boolean running,
        boolean problem,
        int waitingForUser,
        @Nullable Integer waitingForAgent,
        int total,
        int thisMonth) {}
