package io.github.akolpako.jobscrawler.application.model;

import io.github.akolpako.jobscrawler.application.port.in.model.ModelSpending;
import io.github.akolpako.jobscrawler.application.port.in.model.ModelUsageQuery;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import io.github.akolpako.jobscrawler.domain.model.ModelRefusal;
import io.github.akolpako.jobscrawler.domain.run.BuiltInEvaluation;
import io.github.akolpako.jobscrawler.domain.run.Run;
import io.github.akolpako.jobscrawler.domain.run.RunStage;
import io.github.akolpako.jobscrawler.domain.shared.InvalidValueException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Optional;

/** Sums the cost of the runs of the built-in evaluation from their records. */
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
        List<BuiltInEvaluation> evaluations =
                runs.findStartedSince(RunStage.EVALUATE, clock.instant().minus(Duration.ofDays(days))).stream()
                        .map(Run::builtIn)
                        .flatMap(Optional::stream)
                        .toList();
        BigDecimal cost = BigDecimal.ZERO.setScale(2);
        int unpriced = 0;
        for (BuiltInEvaluation evaluation : evaluations) {
            BigDecimal runCost = evaluation.costUsd();
            if (runCost == null) {
                unpriced++;
            } else {
                cost = cost.add(runCost);
            }
        }
        return new ModelSpending(days, evaluations.size(), cost, unpriced);
    }
}
