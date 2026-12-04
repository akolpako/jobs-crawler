package io.github.akolpako.jobscrawler.adapter.in.rest.duplicate;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateDecision;
import io.github.akolpako.jobscrawler.domain.duplicate.JournalVerdict;
import io.github.akolpako.jobscrawler.domain.shared.Actor;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * An entry of the journal of duplicates.
 *
 * @param by        {@code system}, {@code user} or {@code agent} (passing on the user's word)
 * @param vacancyId the vacancy decided on: the one whose text came, or the one the user acted on
 * @param otherId   the other vacancy of the pair
 * @param verdict   {@code merged}, {@code merged_hidden}, {@code parallel}, {@code reposted}, {@code doubtful},
 *                  {@code none}, {@code not_duplicate} or {@code split}
 * @param rule      the row of the rules that gave the verdict; {@code user} for a call of the user
 * @param runId     the collection run of an entry of the server; {@code null} for a call of the user
 * @param signals   what the server read; {@code null} for a call of the user
 * @param threshold the containment from which the text made a strong pair; {@code null} for a call of the user
 */
record DecisionBody(
        Instant at,
        @KeysOf(Actor.class) String by,
        String vacancyId,
        String otherId,
        String pairKey,
        @KeysOf(JournalVerdict.class) String verdict,

        @KeysOf(
                values = {
                    "strong_reference",
                    "strong_text",
                    "similar_text",
                    "similar_title",
                    "parallel_place",
                    "parallel_veto",
                    "none_below",
                    "none_short_text",
                    "none_place",
                    "none_veto",
                    "user"
                })
        String rule,

        @Nullable String runId,
        @Nullable SignalsBody signals,
        @Nullable Double threshold) {

    private static final String USER_RULE = "user";

    static DecisionBody from(DuplicateDecision decision) {
        return switch (decision.call()) {
            case DuplicateDecision.Checked checked ->
                new DecisionBody(
                        decision.at(),
                        ApiKeys.of(decision.by()),
                        decision.vacancyId(),
                        decision.otherId(),
                        decision.pairKey(),
                        ApiKeys.of(decision.verdict()),
                        ApiKeys.of(checked.decision().rule()),
                        checked.runId(),
                        SignalsBody.from(checked.decision().signals(), checked.standing()),
                        checked.threshold());
            case DuplicateDecision.UserCall _ ->
                new DecisionBody(
                        decision.at(),
                        ApiKeys.of(decision.by()),
                        decision.vacancyId(),
                        decision.otherId(),
                        decision.pairKey(),
                        ApiKeys.of(decision.verdict()),
                        USER_RULE,
                        null,
                        null,
                        null);
        };
    }

    static @Nullable DecisionBody ofNullable(@Nullable DuplicateDecision decision) {
        return decision == null ? null : from(decision);
    }
}
