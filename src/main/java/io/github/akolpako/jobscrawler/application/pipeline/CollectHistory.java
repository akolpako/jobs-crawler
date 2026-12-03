package io.github.akolpako.jobscrawler.application.pipeline;

import io.github.akolpako.jobscrawler.application.port.out.collect.LimitResets;
import io.github.akolpako.jobscrawler.application.port.out.run.RunRepository;
import java.util.Objects;

/** What the collect summary reads of past collections: their runs and the resets of limits by hand since. */
public record CollectHistory(RunRepository runs, LimitResets resets) {

    public CollectHistory {
        Objects.requireNonNull(runs, "runs");
        Objects.requireNonNull(resets, "resets");
    }
}
