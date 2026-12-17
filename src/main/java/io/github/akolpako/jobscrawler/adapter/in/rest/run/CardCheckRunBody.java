package io.github.akolpako.jobscrawler.adapter.in.rest.run;

import io.github.akolpako.jobscrawler.adapter.in.rest.shared.ApiKeys;
import io.github.akolpako.jobscrawler.adapter.in.rest.shared.KeysOf;
import io.github.akolpako.jobscrawler.domain.run.CardCheckCounters;
import io.github.akolpako.jobscrawler.domain.run.CardCheckOutcome;
import io.github.akolpako.jobscrawler.domain.run.CardCheckRun;
import java.math.BigDecimal;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The check of the cards of a collect run by a model.
 *
 * @param model      the model the check asked; {@code null} until it chose one, and when it ended without one
 * @param usage      by model, in the order of first use
 * @param costUsd    of every call together, in dollars; {@code null} when the price of a model used is unknown
 * @param judged     cards a verdict was stored for, the rejected and deferred ones included
 * @param rejected   cards filtered without their text
 * @param deferred   cards whose text waits behind the others
 * @param unanswered cards sent that got no verdict
 * @param outcome    how the check ended; {@code null} while it goes, and when the run ended during it
 */
record CardCheckRunBody(
        @Nullable String model,
        List<RunUsageBody> usage,
        @Nullable BigDecimal costUsd,
        int judged,
        int rejected,
        int deferred,
        int unanswered,
        @KeysOf(CardCheckOutcome.class) @Nullable String outcome) {

    static CardCheckRunBody from(CardCheckRun check) {
        CardCheckCounters counters = check.counters();
        return new CardCheckRunBody(
                check.model(),
                check.usage().stream().map(RunUsageBody::from).toList(),
                check.costUsd(),
                counters.judged(),
                counters.rejected(),
                counters.deferred(),
                counters.unanswered(),
                ApiKeys.ofNullable(check.outcome()));
    }
}
