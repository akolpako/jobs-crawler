package io.github.akolpako.jobscrawler.application.evaluation;

import io.github.akolpako.jobscrawler.adapter.out.model.MeasuredModel;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.function.BiFunction;
import java.util.stream.Stream;

/**
 * Measures the rating step of the built-in evaluation with a real model, the large one of a tier or one named by
 * {@code --model}, on a
 * {@link RatingSet}: whether a vacancy that breaks a hard rule is rejected and an ordinary one rated. A developer starts it by hand with
 * a key of their own, as {@link FilterMeasurement}.
 */
public final class RatingMeasurement {

    static final String USAGE = "Nothing was measured: the arguments are <key file> [--tier=economy|balanced|quality]"
            + " [--provider=anthropic|openai|gemini] [--model=<id of the table, needed for openai and gemini, not with --tier>]"
            + " [--set=short|postings|reworded] [--repeats=5] [--limit=0.50].";

    private static final Measurement.Defaults DEFAULTS =
            new Measurement.Defaults(RatingTally.REPEATS, new BigDecimal("0.50"), true, RatingSet.names(), USAGE);

    private RatingMeasurement() {}

    public static void main(String[] args) {
        Measurement.print(() -> report(List.of(args), MeasuredModel::live));
    }

    /** @param models gives each batch a model of its own, paid from the purse */
    static List<String> report(List<String> args, BiFunction<ProviderKind, MeasuredModel.Purse, MeasuredModel> models) {
        return Measurement.report(args, DEFAULTS, order -> measure(order, models));
    }

    private static List<String> measure(
            Measurement.Order order, BiFunction<ProviderKind, MeasuredModel.Purse, MeasuredModel> models) {
        RatingSet set = RatingSet.named(order.set());
        List<RatingBatchRun.Result> results =
                Measurement.sideBySide(FilterDeck.hands(set.all(), order.repeats()).stream()
                        .map(hand -> (Callable<RatingBatchRun.Result>)
                                () -> new RatingBatchRun(hand.rules(), models.apply(order.provider(), order.purse()))
                                        .rate(hand.cases(), order.access()))
                        .toList());
        List<String> failures = results.stream()
                .flatMap(result -> result.failure().stream()
                        .map(failure -> "  a batch of " + result.outcomes().size() + ": " + failure))
                .toList();
        List<RatingOutcome> outcomes =
                results.stream().flatMap(result -> result.outcomes().stream()).toList();
        return Stream.of(
                        List.of(
                                "Set " + order.set(),
                                "Model %s, repeats %d, vacancies %d in %d batches"
                                        .formatted(
                                                order.access()
                                                        .model(AiTask.RATING)
                                                        .model()
                                                        .model(),
                                                order.repeats(),
                                                outcomes.size(),
                                                results.size())),
                        new RatingTally(set, outcomes).lines(),
                        List.of("", "Batches ended early: " + failures.size()),
                        failures,
                        List.of(""),
                        order.purse().lines())
                .flatMap(List::stream)
                .toList();
    }
}
