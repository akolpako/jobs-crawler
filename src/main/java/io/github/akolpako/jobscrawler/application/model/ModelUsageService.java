package io.github.akolpako.jobscrawler.application.model;

import io.github.akolpako.jobscrawler.application.port.in.model.ModelSpending;
import io.github.akolpako.jobscrawler.application.port.in.model.ModelUsageQuery;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.domain.model.ModelRefusal;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;

/**
 * Sums the cost of the runs of the built-in evaluation, of the calls for CV advice and of the card checks of collect
 * runs from their records.
 */
public class ModelUsageService implements ModelUsageQuery {

    private final RunRepository runs;
    private final Clock clock;

    public ModelUsageService(RunRepository runs, Clock clock) {
        this.runs = runs;
        this.clock = clock;
    }

    @Override
    public ModelSpending usage(int days) {
        if (days < 1 || days > MAX_DAYS) {
            throw new InvalidValueException(ModelRefusal.USAGE_DAYS.with(1, MAX_DAYS));
        }
        Instant since = clock.instant().minus(Duration.ofDays(days));
        List<Run> metered = Stream.of(RunStage.EVALUATE, RunStage.CV, RunStage.COLLECT)
                .flatMap(stage -> runs.findStartedSince(stage, since).stream())
                .filter(ModelUsageService::calledModel)
                .toList();
        BigDecimal cost = BigDecimal.ZERO.setScale(2);
        int unpriced = 0;
        for (Run run : metered) {
            BigDecimal runCost = run.modelCostUsd();
            if (runCost == null) {
                unpriced++;
            } else {
                cost = cost.add(runCost);
            }
        }
        return new ModelSpending(days, metered.size(), cost, unpriced);
    }

    // Most collect runs call no model: they are not runs of the spending.
    private static boolean calledModel(Run run) {
        return run.stage() != RunStage.COLLECT
                || run.cardCheck().filter(check -> !check.usage().isEmpty()).isPresent();
    }
}
