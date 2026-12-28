package io.github.akolpako.jobscrawler.application.evaluation;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import io.github.akolpako.jobscrawler.adapter.out.model.ModelTableResources;
import io.github.akolpako.jobscrawler.application.evaluation.MeasurementStores.Access;
import io.github.akolpako.jobscrawler.application.model.TaskModels;
import io.github.akolpako.jobscrawler.application.port.out.model.ModelTables;
import io.github.akolpako.jobscrawler.domain.fixture.ModelRefFixture;
import io.github.akolpako.jobscrawler.domain.model.AiSettings;
import io.github.akolpako.jobscrawler.domain.model.AiTask;
import io.github.akolpako.jobscrawler.domain.model.ApiKey;
import io.github.akolpako.jobscrawler.domain.model.ModelTable;
import io.github.akolpako.jobscrawler.domain.model.ModelTier;
import io.github.akolpako.jobscrawler.domain.model.ProviderAccess;
import io.github.akolpako.jobscrawler.domain.model.ProviderKind;
import io.github.akolpako.jobscrawler.domain.model.TaskChoice;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.json.JsonMapper;

/**
 * What the measurements of the built-in evaluation share: the key file and the arguments a developer gives by hand, the
 * models they ask for and the batches side by side. Nothing here says anything about the key or its file but that it
 * cannot be used.
 */
final class Measurement {

    static final String SKIPPED = "Skipped: no key file was given, so no model was asked.";
    static final String UNUSABLE_KEY = "Nothing was measured: the key file cannot be read or holds no key.";

    private static final int PARALLEL_BATCHES = 4;
    private static final String REPEATS = "--repeats=";
    private static final String LIMIT = "--limit=";
    private static final String TIER = "--tier=";
    private static final String SET = "--set=";
    private static final String PROVIDER = "--provider=";
    private static final String MODEL = "--model=";

    private Measurement() {}

    /**
     * What a measurement does unless its arguments say otherwise.
     *
     * @param anyTier whether the tier can be chosen
     * @param sets    the names of the sets of cases to choose from, the first unless given; empty when there is no choice
     * @param usage   the answer to arguments it does not know
     */
    record Defaults(int repeats, BigDecimal limit, boolean anyTier, List<String> sets, String usage) {

        private String set() {
            return sets.isEmpty() ? "" : sets.getFirst();
        }
    }

    /**
     * A measurement to make: with which models, how often each case and paid from which purse.
     *
     * @param set the name of the set of cases; empty when the measurement has only one
     */
    record Order(ProviderKind provider, Access access, String set, int repeats, MeasurementPurse purse) {}

    /** The program of a measurement: its report goes to the output, and the log of the server stays silent. */
    static void print(Supplier<List<String>> report) {
        ((Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME)).setLevel(Level.ERROR);
        report.get().forEach(System.out::println);
    }

    static List<String> report(List<String> args, Defaults defaults, Function<Order, List<String>> measure) {
        ModelTableResources tables =
                new ModelTableResources(JsonMapper.builder().build());
        List<String> files =
                args.stream().filter(argument -> !argument.startsWith("--")).toList();
        if (files.isEmpty()) {
            return List.of(SKIPPED);
        }
        Optional<Plan> plan = Plan.of(args, defaults, tables);
        if (files.size() > 1 || plan.isEmpty()) {
            return List.of(defaults.usage());
        }
        return key(files.getFirst())
                .map(key -> measure.apply(order(key, plan.get(), tables)))
                .orElse(List.of(UNUSABLE_KEY));
    }

    private static Order order(ProviderAccess key, Plan plan, ModelTableResources tables) {
        ModelTable table = tables.table(plan.provider()).orElseThrow();
        return new Order(
                plan.provider(),
                new Access(key, plan.settings(table), new TaskModels(tables)),
                plan.set(),
                plan.repeats(),
                new MeasurementPurse(table, plan.limit()));
    }

    /** The results of the batches in their order; a few run side by side. */
    static <T> List<T> sideBySide(List<Callable<T>> batches) {
        try (ExecutorService pool = Executors.newFixedThreadPool(PARALLEL_BATCHES)) {
            List<Future<T>> running = batches.stream().map(pool::submit).toList();
            return running.stream().map(Measurement::result).toList();
        }
    }

    private static <T> T result(Future<T> running) {
        try {
            return running.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("The measurement was interrupted", e);
        } catch (ExecutionException e) {
            throw new IllegalStateException("A batch could not be set up", e);
        }
    }

    /** Without a cause: the error of a file names its path. */
    private static Optional<ProviderAccess> key(String file) {
        try {
            return Optional.of(
                    ProviderAccess.of(new ApiKey(Files.readString(Path.of(file)).strip())));
        } catch (IOException | RuntimeException e) {
            return Optional.empty();
        }
    }

    /** @param model the model every task gets; {@code null} for the models of the tier */
    private record Plan(
            String set,
            int repeats,
            BigDecimal limit,
            ModelTier tier,
            ProviderKind provider,
            @Nullable String model) {

        static Optional<Plan> of(List<String> args, Defaults defaults, ModelTables tables) {
            String set = defaults.set();
            int repeats = defaults.repeats();
            BigDecimal limit = defaults.limit();
            ModelTier tier = null;
            ProviderKind provider = ProviderKind.ANTHROPIC;
            String model = null;
            try {
                for (String argument : args) {
                    if (argument.startsWith(REPEATS)) {
                        repeats = Integer.parseInt(value(argument, REPEATS));
                    } else if (argument.startsWith(LIMIT)) {
                        limit = new BigDecimal(value(argument, LIMIT));
                    } else if (defaults.anyTier() && argument.startsWith(TIER)) {
                        tier = ModelTier.valueOf(value(argument, TIER).toUpperCase(Locale.ROOT));
                    } else if (argument.startsWith(PROVIDER)) {
                        provider =
                                ProviderKind.valueOf(value(argument, PROVIDER).toUpperCase(Locale.ROOT));
                    } else if (argument.startsWith(MODEL)) {
                        model = value(argument, MODEL);
                    } else if (argument.startsWith(SET) && defaults.sets().contains(value(argument, SET))) {
                        set = value(argument, SET);
                    } else if (argument.startsWith("--")) {
                        return Optional.empty();
                    }
                }
            } catch (IllegalArgumentException e) {
                return Optional.empty();
            }
            boolean chosen = model == null
                    ? provider == TaskChoice.PRESET_PROVIDER
                    : tier == null && priced(tables, provider, model);
            return chosen && repeats > 0 && limit.signum() > 0
                    ? Optional.of(new Plan(
                            set, repeats, limit, Objects.requireNonNullElse(tier, ModelTier.BALANCED), provider, model))
                    : Optional.empty();
        }

        /** A model given by name works at its default effort. */
        AiSettings settings(ModelTable table) {
            String id = model;
            if (id == null) {
                return AiSettings.preset(tier);
            }
            TaskChoice fixed = new TaskChoice.Fixed(
                    switch (provider) {
                        case ANTHROPIC -> ModelRefFixture.anthropic(id);
                        case OPENAI -> ModelRefFixture.openAi(id);
                        case GEMINI -> ModelRefFixture.gemini(id);
                    },
                    table.find(id).orElseThrow().defaultEffort());
            return AiSettings.EMPTY.withTasks(
                    Arrays.stream(AiTask.values()).collect(Collectors.toMap(Function.identity(), _ -> fixed)));
        }

        /** Without a price a call could not count against the limit. */
        private static boolean priced(ModelTables tables, ProviderKind provider, String model) {
            return tables.table(provider).flatMap(table -> table.find(model)).isPresent();
        }

        private static String value(String argument, String option) {
            return argument.substring(option.length());
        }
    }
}
