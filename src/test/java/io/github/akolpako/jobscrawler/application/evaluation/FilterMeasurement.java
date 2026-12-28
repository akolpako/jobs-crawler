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
 * Measures the built-in filter on {@link FilterCases} with a real model: that of the tier balanced, or one named by
 * {@code --model}. A developer starts it
 * by hand with a key of their own (docs/development.md); no test and no build does, since it costs money. It never
 * says anything about the key or its file but that it cannot be used.
 */
public final class FilterMeasurement {

    static final String USAGE =
            "Nothing was measured: the arguments are <key file> [--provider=anthropic|openai|gemini]"
                    + " [--model=<id of the table, needed for openai and gemini>] [--repeats=20] [--limit=0.30].";

    private static final Measurement.Defaults DEFAULTS =
            new Measurement.Defaults(FilterTally.REPEATS, new BigDecimal("0.30"), false, List.of(), USAGE);

    private FilterMeasurement() {}

    public static void main(String[] args) {
        Measurement.print(() -> report(List.of(args), MeasuredModel::live));
    }

    /** @param models gives each batch a model of its own, paid from the purse */
    static List<String> report(List<String> args, BiFunction<ProviderKind, MeasuredModel.Purse, MeasuredModel> models) {
        return Measurement.report(args, DEFAULTS, order -> measure(order, models));
    }

    private static List<String> measure(
            Measurement.Order order, BiFunction<ProviderKind, MeasuredModel.Purse, MeasuredModel> models) {
        List<FilterCase> cases = FilterCases.all();
        List<FilterBatchRun.Result> results = Measurement.sideBySide(FilterDeck.hands(cases, order.repeats()).stream()
                .map(hand -> (Callable<FilterBatchRun.Result>)
                        () -> new FilterBatchRun(hand.rules(), models.apply(order.provider(), order.purse()))
                                .filter(hand.cases(), order.access()))
                .toList());
        List<String> failures = results.stream()
                .filter(result ->
                        result.outcomes().stream().anyMatch(found -> found.verdict() == FilterOutcome.Verdict.MISSING))
                .map(result -> "  a batch of " + result.outcomes().size() + ": "
                        + result.failure().orElse("the run gave up on a vacancy"))
                .toList();
        List<FilterOutcome> outcomes =
                results.stream().flatMap(result -> result.outcomes().stream()).toList();
        return Stream.of(
                        List.of("Model %s, repeats %d, vacancies %d in %d batches"
                                .formatted(
                                        order.access()
                                                .model(AiTask.HARD_RULES)
                                                .model()
                                                .model(),
                                        order.repeats(),
                                        outcomes.size(),
                                        results.size())),
                        new FilterTally(cases, outcomes).lines(),
                        List.of("", "Batches with a missing verdict: " + failures.size()),
                        failures,
                        List.of(""),
                        order.purse().lines())
                .flatMap(List::stream)
                .toList();
    }
}
