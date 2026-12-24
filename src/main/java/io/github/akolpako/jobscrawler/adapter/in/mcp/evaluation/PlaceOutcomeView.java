package io.github.akolpako.jobscrawler.adapter.in.mcp.evaluation;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpKeys;
import io.github.akolpako.jobscrawler.application.port.in.place.SpellingOutcome;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * What became of an answer on a spelling.
 *
 * @param state    resolved, remote, unsure or ambiguous; {@code null} when the answer was refused
 * @param placeIds the places of a resolved spelling
 * @param refused  why the answer was dropped; {@code null} when it was taken. The spelling waits again
 */
record PlaceOutcomeView(
        String key,
        @Nullable String state,
        List<String> placeIds,
        @Nullable String refused) {

    static PlaceOutcomeView from(SpellingOutcome outcome) {
        return switch (outcome) {
            case SpellingOutcome.Marked marked ->
                new PlaceOutcomeView(
                        marked.key(),
                        McpKeys.of(marked.spelling().state().kind()),
                        marked.spelling().state().placeIds(),
                        null);
            case SpellingOutcome.Refused refused ->
                new PlaceOutcomeView(refused.key(), null, List.of(), refused.reason());
            case SpellingOutcome.NotHeld notHeld ->
                new PlaceOutcomeView(
                        notHeld.key(), null, List.of(), "Not a spelling of this batch, or its lease ran out");
            case SpellingOutcome.AlreadyAnswered answered ->
                new PlaceOutcomeView(
                        answered.key(), null, List.of(), "Already answered and stored: nothing more to send for it");
        };
    }
}
