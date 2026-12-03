package io.github.akolpako.jobscrawler.adapter.in.mcp.duplicate;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpKeys;
import io.github.akolpako.jobscrawler.domain.duplicate.CandidateStanding;
import io.github.akolpako.jobscrawler.domain.duplicate.DuplicateDecision;
import io.github.akolpako.jobscrawler.domain.duplicate.PairSignals;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * An entry of the journal of duplicates.
 *
 * @param by        {@code system}, {@code user} or {@code agent}
 * @param rule      the row of the rules that gave the verdict; {@code user} for a call of the user
 * @param signals   what the server read; {@code null} for a call of the user
 * @param threshold the containment from which the text made a strong pair; {@code null} for a call of the user
 */
record DecisionView(
        Instant at,
        String by,
        String vacancyId,
        String otherId,
        String verdict,
        String rule,
        @Nullable SignalsView signals,
        @Nullable Double threshold) {

    static DecisionView from(DuplicateDecision decision) {
        return switch (decision.call()) {
            case DuplicateDecision.Checked checked ->
                new DecisionView(
                        decision.at(),
                        McpKeys.of(decision.by()),
                        decision.vacancyId(),
                        decision.otherId(),
                        McpKeys.of(decision.verdict()),
                        McpKeys.of(checked.decision().rule()),
                        SignalsView.from(checked.decision().signals(), checked.standing()),
                        checked.threshold());
            case DuplicateDecision.UserCall _ ->
                new DecisionView(
                        decision.at(),
                        McpKeys.of(decision.by()),
                        decision.vacancyId(),
                        decision.otherId(),
                        McpKeys.of(decision.verdict()),
                        "user",
                        null,
                        null);
        };
    }

    /**
     * What the server read about the pair.
     *
     * @param containment the shingles in common over those of the shorter text
     * @param otherStatus {@code open}, {@code closed} or {@code rejected}
     */
    private record SignalsView(
            double containment,
            double lengthRatio,
            int words,
            int otherWords,
            String title,
            boolean levelConflict,
            String place,
            String reference,
            boolean sameSite,
            boolean otherListed,
            String otherStatus) {

        static SignalsView from(PairSignals signals, CandidateStanding standing) {
            return new SignalsView(
                    signals.text().containment(),
                    signals.text().lengthRatio(),
                    signals.text().words(),
                    signals.text().otherWords(),
                    McpKeys.of(signals.title()),
                    signals.levelConflict(),
                    McpKeys.of(signals.place()),
                    McpKeys.of(signals.reference()),
                    standing.sameSite(),
                    standing.seen(),
                    McpKeys.of(standing.status()));
        }
    }
}
