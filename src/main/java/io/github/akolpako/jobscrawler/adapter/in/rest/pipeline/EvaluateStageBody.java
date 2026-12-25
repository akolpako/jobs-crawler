package io.github.akolpako.jobscrawler.adapter.in.rest.pipeline;

import java.time.Instant;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @param leased              of the waiting ones, those in a batch the agent holds now
 * @param lastSubmittedAt     the agent's last submission; {@code null} when there was none
 * @param filtered            every filtered vacancy: by its card, by its text or because its company is blocked
 * @param filteredByCriterion filtered out by a hard filter, by its card or its text, by the filter's key, most first
 * @param ratedByGroup        rated vacancies, new or decided since, by band and {@code watch} for the watch list;
 *                            those of a group still new are {@code byGroup} and {@code watched} of the review stage
 * @param builtIn             the built-in evaluation: whether a run goes or could start
 */
record EvaluateStageBody(
        String key,
        boolean running,
        boolean problem,
        int waitingForUser,
        @Nullable Integer waitingForAgent,
        int waitingForFilter,
        int waitingForRating,
        int leased,
        @Nullable Instant lastSubmittedAt,
        int filtered,
        Map<String, Integer> filteredByCriterion,
        int rated,
        Map<String, Integer> ratedByGroup,
        BuiltInStageBody builtIn) {}
