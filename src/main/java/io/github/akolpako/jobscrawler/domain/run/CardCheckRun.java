package io.github.akolpako.jobscrawler.domain.run;

import io.github.akolpako.jobscrawler.domain.model.Effort;
import io.github.akolpako.jobscrawler.domain.model.ModelRef;
import io.github.akolpako.jobscrawler.domain.model.TokenUsage;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * What only a collect run whose cards a model judged has: the model, what it used, what became of the cards and how
 * the check ended.
 *
 * @param model    {@code null} until the check chose it, and when it ended without one
 * @param effort   {@code null} without a model, when the server knows no levels of it, and in records written before
 *                 runs kept it
 * @param usage    by model, in the order of first use
 * @param outcome  {@code null} while the check goes, and when the run ended during it
 */
public record CardCheckRun(
        @Nullable ModelRef model,
        @Nullable Effort effort,
        List<ModelUsage> usage,
        CardCheckCounters counters,
        @Nullable CardCheckOutcome outcome) {

    public CardCheckRun {
        usage = List.copyOf(usage);
        Objects.requireNonNull(counters, "counters");
    }

    static CardCheckRun started() {
        return new CardCheckRun(null, null, List.of(), CardCheckCounters.ZERO, null);
    }

    /** The cost of every call together; {@code null} when the price of a model used is unknown. */
    public @Nullable BigDecimal costUsd() {
        return ModelUsage.totalCostUsd(usage);
    }

    /** @throws IllegalStateException when the check is over, or its model is chosen already */
    CardCheckRun withModel(ModelRef chosen, @Nullable Effort level) {
        requireGoing();
        if (model != null) {
            throw new IllegalStateException("The model of a card check is chosen once");
        }
        return new CardCheckRun(Objects.requireNonNull(chosen, "model"), level, usage, counters, null);
    }

    CardCheckRun used(ModelRef used, TokenUsage tokens, @Nullable BigDecimal cost) {
        requireGoing();
        return new CardCheckRun(model, effort, ModelUsage.add(usage, used, tokens, cost), counters, null);
    }

    CardCheckRun counted(CardCheckCounters more) {
        requireGoing();
        return new CardCheckRun(model, effort, usage, counters.plus(more), null);
    }

    CardCheckRun ended(CardCheckOutcome how) {
        requireGoing();
        return new CardCheckRun(model, effort, usage, counters, Objects.requireNonNull(how, "outcome"));
    }

    private void requireGoing() {
        if (outcome != null) {
            throw new IllegalStateException("The card check is over: " + outcome);
        }
    }
}
