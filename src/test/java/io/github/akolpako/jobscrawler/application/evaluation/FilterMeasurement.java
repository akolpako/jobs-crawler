package io.github.akolpako.jobscrawler.application.evaluation;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import io.github.akolpako.jobscrawler.adapter.out.model.MeasuredModel;
import io.github.akolpako.jobscrawler.adapter.out.model.ModelTableResources;
import io.github.akolpako.jobscrawler.domain.model.ApiKey;
import io.github.akolpako.jobscrawler.domain.model.KnownModel;
import io.github.akolpako.jobscrawler.domain.model.ModelChooser;
import io.github.akolpako.jobscrawler.domain.model.ModelTable;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.TierChoice;
import io.github.akolpako.jobscrawler.domain.run.ChosenModels;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.json.JsonMapper;

/**
 * Measures the built-in filter with the real model of the tier balanced on {@link FilterCases}. A developer starts it
 * by hand with a key of their own (docs/development.md); no test and no build does, since it costs money. It never
 * says anything about the key or its file but that it cannot be used.
 */
public final class FilterMeasurement {

    static final String SKIPPED = "Skipped: no key file was given, so no model was asked.";
    static final String UNUSABLE_KEY = "Nothing was measured: the key file cannot be read or holds no key.";
    static final String USAGE = "Nothing was measured: the arguments are <key file> [--repeats=20] [--limit=0.30].";

    private static final int PARALLEL_BATCHES = 4;
    private static final String REPEATS = "--repeats=";
    private static final String LIMIT = "--limit=";

    private FilterMeasurement() {}

    public static void main(String[] args) {
        ((Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME)).setLevel(Level.ERROR);
        report(List.of(args), MeasuredModel::live).forEach(System.out::println);
    }

    /** @param models gives each batch a model of its own, paid from the purse */
    static List<String> report(List<String> args, Function<MeasuredModel.Purse, MeasuredModel> models) {
        List<String> files =
                args.stream().filter(argument -> !argument.startsWith("--")).toList();
        if (files.isEmpty()) {
            return List.of(SKIPPED);
        }
        Optional<Plan> plan = Plan.of(args);
        if (files.size() > 1 || plan.isEmpty()) {
            return List.of(USAGE);
        }
        return key(files.getFirst())
                .map(key -> measure(key, plan.get(), models))
                .orElse(List.of(UNUSABLE_KEY));
    }

    private static List<String> measure(ApiKey key, Plan plan, Function<MeasuredModel.Purse, MeasuredModel> models) {
        ModelTable table = new ModelTableResources(JsonMapper.builder().build())
                .table(ProviderKind.ANTHROPIC)
                .orElseThrow();
        FilterBatchRun.Access access = new FilterBatchRun.Access(key, balanced(table), table);
        MeasurementPurse purse = new MeasurementPurse(table, plan.limit());
        List<FilterCase> cases = FilterCases.all();
        List<FilterBatchRun.Result> results =
                run(FilterDeck.hands(cases, plan.repeats()), access, () -> models.apply(purse));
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
                                .formatted(access.models().small(), plan.repeats(), outcomes.size(), results.size())),
                        new FilterTally(cases, outcomes).lines(),
                        List.of("", "Batches with a missing verdict: " + failures.size()),
                        failures,
                        List.of(""),
                        purse.lines())
                .flatMap(List::stream)
                .toList();
    }

    private static List<FilterBatchRun.Result> run(
            List<FilterDeck.Hand> hands, FilterBatchRun.Access access, Supplier<MeasuredModel> models) {
        try (ExecutorService pool = Executors.newFixedThreadPool(PARALLEL_BATCHES)) {
            List<Future<FilterBatchRun.Result>> running = new ArrayList<>();
            for (FilterDeck.Hand hand : hands) {
                running.add(
                        pool.submit(() -> new FilterBatchRun(hand.rules(), models.get()).filter(hand.cases(), access)));
            }
            return running.stream().map(FilterMeasurement::result).toList();
        }
    }

    private static FilterBatchRun.Result result(Future<FilterBatchRun.Result> running) {
        try {
            return running.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("The measurement was interrupted", e);
        } catch (ExecutionException e) {
            throw new IllegalStateException("A batch could not be set up", e);
        }
    }

    private static ChosenModels balanced(ModelTable table) {
        TierChoice choice = ModelChooser.choose(
                ModelTier.BALANCED,
                table,
                table.models().stream().map(KnownModel::id).collect(Collectors.toUnmodifiableSet()));
        return new ChosenModels(
                Objects.requireNonNull(choice.small()).model(),
                Objects.requireNonNull(choice.large()).model(),
                null,
                null);
    }

    /** Without a cause: the error of a file names its path. */
    private static Optional<ApiKey> key(String file) {
        try {
            return Optional.of(new ApiKey(Files.readString(Path.of(file)).strip()));
        } catch (IOException | RuntimeException e) {
            return Optional.empty();
        }
    }

    private record Plan(int repeats, BigDecimal limit) {

        static Optional<Plan> of(List<String> args) {
            int repeats = FilterTally.REPEATS;
            BigDecimal limit = new BigDecimal("0.30");
            try {
                for (String argument : args) {
                    if (argument.startsWith(REPEATS)) {
                        repeats = Integer.parseInt(argument.substring(REPEATS.length()));
                    } else if (argument.startsWith(LIMIT)) {
                        limit = new BigDecimal(argument.substring(LIMIT.length()));
                    } else if (argument.startsWith("--")) {
                        return Optional.empty();
                    }
                }
            } catch (NumberFormatException e) {
                return Optional.empty();
            }
            return repeats > 0 && limit.signum() > 0 ? Optional.of(new Plan(repeats, limit)) : Optional.empty();
        }
    }
}
