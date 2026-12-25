package io.github.akolpako.jobscrawler.adapter.in.mcp.collect;

import io.github.akolpako.jobscrawler.adapter.in.mcp.shared.McpKeys;
import io.github.akolpako.jobscrawler.domain.model.ModelRef;
import io.github.akolpako.jobscrawler.domain.run.CardCheckCounters;
import io.github.akolpako.jobscrawler.domain.run.CardCheckRun;
import org.jspecify.annotations.Nullable;

/**
 * The check of the cards of a collect run by a model.
 *
 * @param provider   whose model the check asked; {@code null} until it chose one, and when it ended without one
 * @param judged     cards a verdict was stored for, the rejected and deferred ones included
 * @param rejected   cards filtered without their text
 * @param deferred   cards whose text waits behind the others
 * @param unanswered cards sent that got no verdict
 * @param outcome    how the check ended; {@code null} while it goes, and when the run ended during it
 */
public record CardCheckView(
        @Nullable String provider,
        int judged,
        int rejected,
        int deferred,
        int unanswered,
        @Nullable String outcome) {

    static CardCheckView from(CardCheckRun check) {
        CardCheckCounters counters = check.counters();
        ModelRef model = check.model();
        return new CardCheckView(
                model == null ? null : McpKeys.of(model.provider()),
                counters.judged(),
                counters.rejected(),
                counters.deferred(),
                counters.unanswered(),
                McpKeys.ofNullable(check.outcome()));
    }
}
