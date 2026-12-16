package io.github.akolpako.jobscrawler.application.collect;

import io.github.akolpako.jobscrawler.application.port.out.collect.RequestBudget;
import io.github.akolpako.jobscrawler.application.shared.PipelineClock;
import io.github.akolpako.jobscrawler.application.shared.Sleeper;
import io.github.akolpako.jobscrawler.domain.config.SourceConfig;
import java.util.random.RandomGenerator;

/**
 * Sets the pace of requests to a source: the daily budget, the pause between requests and its random spread. Each
 * collection run gets its own caller.
 */
public final class SourcePacing {

    private final RequestBudget budget;
    private final Sleeper sleeper;
    private final RandomGenerator random;
    private final PipelineClock clock;

    public SourcePacing(RequestBudget budget, Sleeper sleeper, RandomGenerator random, PipelineClock clock) {
        this.budget = budget;
        this.sleeper = sleeper;
        this.random = random;
        this.clock = clock;
    }

    PoliteCaller caller(SourceConfig config, CollectProgress progress) {
        SourceThrottle throttle = new SourceThrottle(config.id(), budget, clock, clock.zone());
        return new PoliteCaller(throttle, config.limits(), sleeper, random, progress);
    }
}
