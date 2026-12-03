package io.github.akolpako.jobscrawler.adapter.in.rest.pipeline;

import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @param waitingForUser the new vacancies of the bands and the possible duplicates
 * @param byGroup        new vacancies by band (green, yellow, red), those on the watch list left out
 * @param duplicates     possible duplicates the user has not decided on yet
 */
record ReviewStageBody(
        String key,
        boolean running,
        boolean problem,
        int waitingForUser,
        @Nullable Integer waitingForAgent,
        Map<String, Integer> byGroup,
        int watched,
        int rejected,
        int closed,
        int duplicates) {}
