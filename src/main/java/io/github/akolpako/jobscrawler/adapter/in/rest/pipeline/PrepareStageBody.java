package io.github.akolpako.jobscrawler.adapter.in.rest.pipeline;

import org.jspecify.annotations.Nullable;

record PrepareStageBody(
        String key,
        boolean running,
        boolean problem,
        int waitingForUser,
        @Nullable Integer waitingForAgent,
        int notStarted,
        int inWork,
        int ready,
        int closed) {}
